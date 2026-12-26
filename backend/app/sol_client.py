import asyncio
import json
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager
from typing import Any, TypeVar

import httpx
from pydantic import ValidationError

from app.config import MODEL_NAME, REASONING_EFFORT, Settings, load_settings
from app.errors import ServiceError, upstream_failure
from app.models import DishIdeas, RecognitionResult, RecommendationResult, Recipe, DishIdea, SearchRecipes
from app.search import SEARCH_RULES

T = TypeVar("T", RecognitionResult, RecommendationResult, DishIdeas)

MAX_UPSTREAM_RESPONSE_BYTES = 1_048_576  # 1 MiB
TOTAL_REQUEST_TIMEOUT_SECONDS = 95.0

RECOGNIZE_SCHEMA: dict[str, Any] = {
    "type": "json_schema",
    "name": "ingredient_recognition",
    "strict": True,
    "schema": {
        "type": "object",
        "additionalProperties": False,
        "required": ["items"],
        "properties": {
            "items": {
                "type": "array",
                "items": {
                    "type": "object",
                    "additionalProperties": False,
                    "required": ["name", "category", "needs_review"],
                    "properties": {
                        "name": {"type": "string"},
                        "category": {"type": "string"},
                        "needs_review": {"type": "boolean"},
                    },
                },
            }
        },
    },
}

RECOMMEND_SCHEMA: dict[str, Any] = {
    "type": "json_schema",
    "name": "recipe_recommendations",
    "strict": True,
    "schema": {
        "type": "object",
        "additionalProperties": False,
        "required": ["recipes"],
        "properties": {
            "recipes": {
                "type": "array",
                "items": {
                    "type": "object",
                    "additionalProperties": False,
                    "required": [
                        "id",
                        "title",
                        "summary",
                        "cook_minutes",
                        "difficulty",
                        "equipment_used",
                        "calories_kcal",
                        "match_percent",
                        "matched_ingredients",
                        "missing_ingredients",
                        "substitutions",
                        "steps",
                    ],
                    "properties": {
                        "id": {"type": "string"},
                        "title": {"type": "string"},
                        "summary": {"type": "string"},
                        "cook_minutes": {"type": "integer"},
                        "difficulty": {"type": "string"},
                        "equipment_used": {"type": "array", "items": {"type": "string"}},
                        "calories_kcal": {"type": "integer"},
                        "match_percent": {"type": "integer"},
                        "matched_ingredients": {"type": "array", "items": {"type": "string"}},
                        "missing_ingredients": {"type": "array", "items": {"type": "string"}},
                        "substitutions": {
                            "type": "array",
                            "items": {
                                "type": "object",
                                "additionalProperties": False,
                                "required": ["missing", "substitute", "note"],
                                "properties": {
                                    "missing": {"type": "string"},
                                    "substitute": {"type": "string"},
                                    "note": {"type": "string"},
                                },
                            },
                        },
                        "steps": {
                            "type": "array",
                            "items": {
                                "type": "object",
                                "additionalProperties": False,
                                "required": ["id", "title", "heat", "instruction", "tip", "timer_seconds"],
                                "properties": {
                                    "id": {"type": "integer"},
                                    "title": {"type": "string"},
                                    "heat": {"type": "string"},
                                    "instruction": {"type": "string"},
                                    "tip": {"type": "string"},
                                    "timer_seconds": {"type": ["integer", "null"]},
                                },
                            },
                        },
                    },
                },
            }
        },
    },
}


def default_http_client() -> httpx.AsyncClient:
    return httpx.AsyncClient(
        timeout=httpx.Timeout(connect=15.0, write=30.0, read=75.0, pool=15.0),
        limits=httpx.Limits(max_connections=12, max_keepalive_connections=6),
        follow_redirects=False,
    )


def extract_output_text(response_json: Any) -> str:
    """遍历 Responses 接口的 output 数组，提取 assistant message 中的 output_text。"""
    if not isinstance(response_json, dict):
        raise ServiceError(502, "invalid_model_output", "模型返回顶层结构异常。", True)
    output = response_json.get("output")
    if not isinstance(output, list):
        raise ServiceError(502, "invalid_model_output", "模型返回缺少 output 列表。", True)
    chunks: list[str] = []
    for item in output:
        if not isinstance(item, dict) or item.get("type") != "message":
            continue
        content = item.get("content")
        if not isinstance(content, list):
            continue
        for part in content:
            if isinstance(part, dict) and part.get("type") == "output_text":
                text = part.get("text")
                if isinstance(text, str):
                    chunks.append(text)
    return "".join(chunks).strip()


def iter_sse_frames(lines: list[str]) -> list[tuple[str, str]]:
    """纯函数：按标准 SSE 空行边界解析事件帧（供单测与流式复用）。"""
    frames: list[tuple[str, str]] = []
    event_name = ""
    data_parts: list[str] = []
    for raw_line in lines:
        line = raw_line.rstrip("\r")
        if line == "":
            if data_parts or event_name:
                frames.append((event_name, "\n".join(data_parts)))
                event_name = ""
                data_parts = []
            continue
        if line.startswith(":"):
            continue
        if line.startswith("event:"):
            event_name = line[6:].strip()
        elif line.startswith("data:"):
            val = line[5:]
            if val.startswith(" "):
                val = val[1:]
            data_parts.append(val)
    if data_parts or event_name:
        frames.append((event_name, "\n".join(data_parts)))
    return frames


def _headers(settings: Settings, stream: bool = False) -> dict[str, str]:
    return {
        "Authorization": f"Bearer {settings.api_key}",
        "Content-Type": "application/json",
        "Accept": "text/event-stream" if stream else "application/json",
        "User-Agent": "lingchu-backend/1.5.1",
    }


def _map_status_error(status_code: int) -> ServiceError:
    if status_code in (401, 403):
        return ServiceError(502, "upstream_auth_failed", "模型网关鉴权失败，请检查服务端配置。", False)
    if status_code == 429:
        return ServiceError(429, "upstream_rate_limited", "模型服务请求过于频繁，请稍后再试。", True)
    if status_code == 504:
        return ServiceError(504, "upstream_timeout", "模型网关响应超时，请稍后重试。", True)
    return upstream_failure()


def _build_messages(developer_prompt: str, user_text: str, image: str | None = None) -> list[dict[str, Any]]:
    user_content: list[dict[str, Any]] = [{"type": "input_text", "text": user_text}]
    if image:
        user_content.append({"type": "input_image", "image_url": image})
    return [
        {"role": "developer", "content": [{"type": "input_text", "text": developer_prompt}]},
        {"role": "user", "content": user_content},
    ]


class SolClient:
    def __init__(self, settings: Settings | None = None, http_client: httpx.AsyncClient | None = None):
        self.settings = settings or load_settings()
        self._external_client = http_client

    @asynccontextmanager
    async def _client_ctx(self) -> AsyncIterator[httpx.AsyncClient]:
        if self._external_client is not None:
            yield self._external_client
        else:
            async with default_http_client() as temp_client:
                yield temp_client

    async def _post_json(self, payload: dict[str, Any]) -> dict[str, Any]:
        url = f"{self.settings.base_url}/responses"
        try:
            async with asyncio.timeout(TOTAL_REQUEST_TIMEOUT_SECONDS):
                async with self._client_ctx() as client:
                    resp = await client.post(url, headers=_headers(self.settings, False), json=payload)
        except (TimeoutError, httpx.TimeoutException) as exc:
            raise ServiceError(504, "upstream_timeout", "模型思考超时，请稍后重试。", True) from exc
        except httpx.HTTPError as exc:
            raise upstream_failure() from exc

        if resp.status_code >= 400:
            raise _map_status_error(resp.status_code)
        if len(resp.content) > MAX_UPSTREAM_RESPONSE_BYTES:
            raise ServiceError(502, "upstream_response_too_large", "模型响应超出大小限制。", True)
        try:
            parsed = resp.json()
        except ValueError as exc:
            raise ServiceError(502, "invalid_model_output", "模型未返回合法 JSON。", True) from exc
        if not isinstance(parsed, dict):
            raise ServiceError(502, "invalid_model_output", "模型返回顶层类型错误。", True)
        return parsed

    async def structured(
        self,
        developer_prompt: str,
        user_text: str,
        model_cls: type[T],
        image: str | None = None,
    ) -> T:
        schema = {RecognitionResult: RECOGNIZE_SCHEMA, RecommendationResult: RECOMMEND_SCHEMA,
                  SearchRecipes: RECOMMEND_SCHEMA, DishIdeas: SEARCH_RULES["ideasFormat"]}[model_cls]
        payload = {
            "model": MODEL_NAME,
            "reasoning": {"effort": REASONING_EFFORT},
            "input": _build_messages(developer_prompt, user_text, image=image),
            "text": {"format": schema},
        }
        data = await self._post_json(payload)
        text = extract_output_text(data)
        if not text:
            raise ServiceError(502, "invalid_model_output", "模型返回内容为空，请重试。", True)
        try:
            raw_obj = json.loads(text)
            # Search returns independent cards. Preserve valid siblings if one row is malformed.
            if model_cls in (DishIdeas, SearchRecipes):
                key, item, limit = ("ideas", DishIdea, 5) if model_cls is DishIdeas else ("recipes", Recipe, 3)
                if isinstance(raw_obj, dict) and isinstance(raw_obj.get(key), list):
                    valid = []
                    for row in raw_obj[key][:limit]:
                        try:
                            valid.append(item.model_validate(row))
                        except ValidationError:
                            continue
                    if raw_obj[key] and not valid:
                        raise ValueError("invalid search response")
                    raw_obj[key] = valid
            return model_cls.model_validate(raw_obj)
        except (ValueError, ValidationError) as exc:
            raise ServiceError(502, "invalid_model_output", "模型输出未通过契约校验。", True) from exc

    async def answer(self, developer_prompt: str, user_text: str) -> str:
        payload = {
            "model": MODEL_NAME,
            "reasoning": {"effort": REASONING_EFFORT},
            "input": _build_messages(developer_prompt, user_text),
        }
        data = await self._post_json(payload)
        text = extract_output_text(data)
        if not text:
            raise ServiceError(502, "invalid_model_output", "主厨未返回有效回答。", True)
        return text

    @asynccontextmanager
    async def stream(self, developer_prompt: str, user_text: str) -> AsyncIterator[AsyncIterator[str]]:
        payload = {
            "model": MODEL_NAME,
            "reasoning": {"effort": REASONING_EFFORT},
            "stream": True,
            "input": _build_messages(developer_prompt, user_text),
        }
        url = f"{self.settings.base_url}/responses"
        async with self._client_ctx() as client:
            try:
                stream_cm = client.stream("POST", url, headers=_headers(self.settings, True), json=payload)
                resp = await asyncio.wait_for(stream_cm.__aenter__(), timeout=30.0)
            except (TimeoutError, httpx.TimeoutException) as exc:
                raise ServiceError(504, "upstream_timeout", "连接模型流式服务超时。", True) from exc
            except httpx.HTTPError as exc:
                raise upstream_failure() from exc

            try:
                if resp.status_code >= 400:
                    raise _map_status_error(resp.status_code)
                ctype = (resp.headers.get("content-type") or "").lower()
                if "text/event-stream" not in ctype:
                    raise ServiceError(502, "invalid_upstream_stream", "上游未返回事件流格式。", True)

                async def delta_iter() -> AsyncIterator[str]:
                    event_name = ""
                    data_parts: list[str] = []
                    completed_seen = False
                    total_chars = 0
                    chunks: list[str] = []
                    frame_size = 0

                    def _handle_frame(ev: str, raw_data: str) -> str | None:
                        nonlocal completed_seen, total_chars
                        if not raw_data or raw_data == "[DONE]" or ev == "ping":
                            return None
                        try:
                            obj = json.loads(raw_data)
                        except ValueError as exc:
                            raise ServiceError(502, "invalid_upstream_stream", "回答数据不完整，请重试。", True) from exc
                        if not isinstance(obj, dict) or obj.get("error") is not None:
                            raise ServiceError(502, "upstream_stream_failed", "回答生成中断，请重试。", True)
                        ev_type = obj.get("type") or ev
                        piece = ""
                        if ev_type == "response.output_text.delta":
                            piece = obj.get("delta")
                            if not isinstance(piece, str):
                                raise ServiceError(502, "invalid_upstream_stream", "回答数据不完整，请重试。", True)
                        elif ev_type == "response.completed":
                            response = obj.get("response", obj)
                            if (not isinstance(response, dict) or response.get("error") is not None
                                    or response.get("status", "completed") != "completed"):
                                raise ServiceError(502, "stream_incomplete", "模型没有完成回答，请重试。", True)
                            received = "".join(chunks).lstrip()
                            if "output_text" in response or "output" in response:
                                final = response.get("output_text")
                                if not isinstance(final, str) or not final.strip():
                                    final = extract_output_text(response)
                                final = final.strip()
                                if final == received.rstrip():
                                    pass
                                elif final.startswith(received):
                                    piece = final[len(received):]
                                else:
                                    raise ServiceError(502, "stream_incomplete", "模型返回的正文前后不一致，请重试。", True)
                            if not received and not piece:
                                raise ServiceError(502, "invalid_model_output", "主厨未返回有效回答。", True)
                            completed_seen = True
                        elif ev_type == "response.incomplete":
                            raise ServiceError(502, "stream_incomplete", "模型输出因长度或策略未完整结束。", True)
                        elif ev_type in ("response.failed", "response.cancelled", "error"):
                            raise ServiceError(502, "upstream_stream_failed", "回答生成中断，请重试。", True)
                        if not piece:
                            return None
                        total_chars += len(piece)
                        if total_chars > 32_000:
                            raise ServiceError(502, "upstream_response_too_large", "回答长度超出上限。", False)
                        chunks.append(piece)
                        return piece

                    try:
                        async with asyncio.timeout(TOTAL_REQUEST_TIMEOUT_SECONDS):
                            async for raw_line in resp.aiter_lines():
                                line = raw_line.rstrip("\r")
                                if line == "":
                                    if data_parts or event_name:
                                        piece = _handle_frame(event_name, "\n".join(data_parts))
                                        event_name = ""
                                        data_parts = []
                                        frame_size = 0
                                        if piece:
                                            yield piece
                                        if completed_seen:
                                            return
                                    continue
                                if line.startswith(":"):
                                    continue
                                if line.startswith("event:"):
                                    event_name = line[6:].strip()
                                elif line.startswith("data:"):
                                    val = line[5:]
                                    if val.startswith(" "):
                                        val = val[1:]
                                    frame_size += len(val.encode("utf-8")) + 1
                                    if frame_size > MAX_UPSTREAM_RESPONSE_BYTES:
                                        raise ServiceError(502, "upstream_response_too_large", "回答数据包超出上限。", False)
                                    data_parts.append(val)
                            if data_parts or event_name:
                                piece = _handle_frame(event_name, "\n".join(data_parts))
                                if piece:
                                    yield piece
                    except (TimeoutError, httpx.TimeoutException) as exc:
                        raise ServiceError(504, "upstream_timeout", "流式回答超时中断，请重试。", True) from exc
                    except httpx.HTTPError as exc:
                        raise ServiceError(502, "upstream_network_error", "网络波动导致流式传输中断。", True) from exc

                    if not completed_seen:
                        raise ServiceError(502, "stream_incomplete", "连接提前断开，回答可能不完整。", True)

                yield delta_iter()
            finally:
                await stream_cm.__aexit__(None, None, None)
