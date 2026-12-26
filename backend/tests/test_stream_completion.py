import asyncio
import json

import httpx
import pytest

from app.config import Settings
from app.errors import ServiceError
from app.sol_client import SolClient


def _read(*frames: dict, terminate: bool = True) -> list[str]:
    payload = "\n\n".join("data: " + json.dumps(frame, ensure_ascii=False) for frame in frames)
    if terminate:
        payload += "\n\n"

    def serve(request: httpx.Request) -> httpx.Response:
        assert request.url.path == "/custom/responses"
        return httpx.Response(200, headers={"Content-Type": "text/event-stream"}, content=payload.encode())

    async def exercise() -> list[str]:
        async with httpx.AsyncClient(transport=httpx.MockTransport(serve)) as http:
            client = SolClient(Settings("https://test.invalid/custom", "fixture"), http)
            async with client.stream("仅提供烹饪建议", "番茄怎么炒？") as stream:
                return [text async for text in stream]

    return asyncio.run(exercise())


def _delta(text: str) -> dict:
    return {"type": "response.output_text.delta", "delta": text}


def _done(**response) -> dict:
    return {"type": "response.completed", "response": response}


@pytest.mark.parametrize("status", ["failed", "incomplete", "cancelled", "in_progress"])
def test_completed_event_with_unfinished_response_is_an_interruption(status):
    with pytest.raises(ServiceError) as exc:
        _read(_delta("半句"), _done(status=status))
    assert exc.value.detail.retryable


def test_completed_partial_and_final_only_responses():
    final = _done(status="completed", output_text="先备菜，再开火。")
    assert _read(final) == ["先备菜，再开火。"]
    assert _read(_delta("先备菜"), final, terminate=False) == ["先备菜", "，再开火。"]
    assert _read(_delta("先备菜，再开火。"), final) == ["先备菜，再开火。"]
    assert _read(_delta("少放盐"), _done(status="completed")) == ["少放盐"]
    assert _read(_done(output=[{"type": "message", "content": [
        {"type": "output_text", "text": "慢慢翻炒"}
    ]}])) == ["慢慢翻炒"]
    fenced = "```\n碗汁：生抽2勺 + 香醋1勺\n```"
    assert _read(_delta(fenced + "\n"), _done(status="completed", output_text=fenced)) == [fenced + "\n"]


def test_mismatched_final_answer_or_embedded_error_must_not_complete():
    for final in (_done(output_text="另一个回答"), _done(error={"message": "private upstream detail"}),
                  {"type": "response.completed", "response": 123}):
        with pytest.raises(ServiceError) as exc:
            _read(_delta("先备菜"), final)
        assert "private upstream detail" not in exc.value.detail.message
    with pytest.raises(ServiceError):
        _read(_done(status="completed"))


def test_last_frame_without_separator_still_respects_limit():
    with pytest.raises(ServiceError) as exc:
        _read(_delta("炒" * 32_001), terminate=False)
    assert exc.value.detail.code == "upstream_response_too_large"
