import os
import tomllib
from dataclasses import dataclass, field
from pathlib import Path
from urllib.parse import urlsplit

from app.errors import ServiceError

MODEL_NAME = os.getenv("AI_CHEF_MODEL", "").strip() or "gpt-6.2-sol"
REASONING_EFFORT = os.getenv("AI_CHEF_REASONING_EFFORT", "").strip().lower() or "medium"
PORT = 18790
LOOPBACK_HOSTS = frozenset({"127.0.0.1", "localhost", "::1"})


@dataclass(frozen=True, slots=True)
class Settings:
    base_url: str = field(repr=False)
    api_key: str = field(repr=False)


def get_bind_host() -> str:
    return os.getenv("AI_CHEF_HOST", "127.0.0.1").strip() or "127.0.0.1"


def get_lan_token() -> str:
    return os.getenv("AI_CHEF_LAN_TOKEN", "").strip()


def validate_server_bind(host: str, lan_token: str) -> None:
    if host.lower() not in LOOPBACK_HOSTS and len(lan_token) < 12:
        raise RuntimeError(
            "安全限制：监听非本机回环地址时，必须设置不少于 12 位的环境变量 AI_CHEF_LAN_TOKEN。"
        )


def load_settings() -> Settings:
    if REASONING_EFFORT not in {"minimal", "low", "medium", "high", "xhigh"}:
        raise ServiceError(503, "model_not_configured", "模型推理强度配置无效。")
    env_url = os.getenv("AI_CHEF_BASE_URL")
    env_key = os.getenv("AI_CHEF_API_KEY")

    # 成对校验：禁止只配其中一项而从 Codex 配置借用另一项
    if (env_url is not None) != (env_key is not None):
        raise ServiceError(
            503,
            "model_not_configured",
            "环境变量 AI_CHEF_BASE_URL 与 AI_CHEF_API_KEY 必须成对同时配置。",
        )

    try:
        if env_url is not None and env_key is not None:
            base_url, key = env_url, env_key
        else:
            with (Path.home() / ".codex" / "config.toml").open("rb") as handle:
                custom = tomllib.load(handle).get("model_providers", {}).get("custom", {})
            base_url = custom.get("base_url")
            key = custom.get("experimental_bearer_token")

        if not isinstance(base_url, str) or not isinstance(key, str):
            raise ValueError
        base_url, key = base_url.strip().rstrip("/"), key.strip()
        url = urlsplit(base_url)
        host = (url.hostname or "").lower()
        scheme_ok = url.scheme == "https" or (url.scheme == "http" and host in LOOPBACK_HOSTS)
        if (
            not scheme_ok
            or not host
            or url.username is not None
            or url.query
            or url.fragment
            or "?" in base_url
            or "#" in base_url
            or any(ch.isspace() for ch in base_url)
            or not key
            or not all(33 <= ord(ch) <= 126 for ch in key)
            or key in base_url
        ):
            raise ValueError
        _ = url.port
        return Settings(base_url, key)
    except (OSError, ValueError, AttributeError):
        pass
    raise ServiceError(503, "model_not_configured", "模型网关配置缺失、非 HTTPS 或无效。")
