"""Regenerate the versioned, offline API contract from FastAPI's Pydantic models."""
import json
from pathlib import Path

from pydantic.json_schema import models_json_schema

from app.models import (
    ChefAskRequest, ChefAskResponse, ErrorResponse, HealthResponse,
    RecognizeResponse, RecommendRequest, RecommendResponse,
    DishSearchRequest, DishIdeasResponse, DishGenerationRequest,
)

TARGET = Path(__file__).resolve().parents[1] / "contracts" / "api-v1.schema.json"


def export() -> dict:
    models = [ChefAskRequest, ChefAskResponse, ErrorResponse, HealthResponse,
              RecognizeResponse, RecommendRequest, RecommendResponse,
              DishSearchRequest, DishIdeasResponse, DishGenerationRequest]
    _, document = models_json_schema(
        [(model, "validation") for model in models], ref_template="#/defs/{model}"
    )
    # Keep the existing public #/defs/... reference paths for consumers.
    return {
        "$schema": "https://json-schema.org/draft/2020-12/schema",
        "title": "LingChu API v1 Contracts",
        "version": "1.5.0",
        "defs": document["$defs"],
    }


if __name__ == "__main__":
    TARGET.write_text(json.dumps(export(), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
