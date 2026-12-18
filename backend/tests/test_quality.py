import json
from contextlib import asynccontextmanager
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.main import app, get_sol_client
from app.models import Ingredient, Recipe, RecipeStep, RecommendationResult, UserProfile
from app.rag import load_kb, retrieve_for_recommend
from app.safety import AnswerGuard, filter_recipes
from export_contract import export, TARGET

PROFILE = UserProfile(spice_level="微辣", max_minutes=30)
ROOT = Path(__file__).resolve().parents[2]


def recipe(title="土豆烧牛肉", matched=("土豆", "牛肉"), missing=()):
    return Recipe(id="r", title=title, summary="", cook_minutes=12, difficulty="简单",
                  equipment_used=[], calories_kcal=100, match_percent=100,
                  matched_ingredients=list(matched), missing_ingredients=list(missing), substitutions=[],
                  steps=[RecipeStep(id=1, title="烧制", instruction="加热", tip="", timer_seconds=30)])


class FakeClient:
    async def structured(self, *args, **kw):
        return RecommendationResult(recipes=[
            recipe("缺三", ["土豆"], ["牛肉", "洋葱", "青椒"]),
            recipe("土豆丝", ["土豆"]),
            recipe("上一批", ["土豆"], ["鸡蛋"]),
            recipe(),
        ])

    async def answer(self, *args):
        return "先备菜。加花生油。撒香菜"

    @asynccontextmanager
    async def stream(self, *args):
        async def tokens():
            for text in ["先备菜。加花", "生油。撒香", "菜"]:
                yield text
        yield tokens()


@pytest.fixture
def client():
    app.dependency_overrides[get_sol_client] = FakeClient
    try:
        with TestClient(app) as c:
            yield c
    finally:
        app.dependency_overrides.pop(get_sol_client, None)


def test_correct_ingredient_lists_and_score():
    r = filter_recipes([recipe()], PROFILE, [Ingredient(name="土豆")])[0]
    assert (r.matched_ingredients, r.missing_ingredients, r.match_percent) == (["土豆"], ["牛肉"], 50)
    alt = recipe("配菜", ["葱", "洋葱"], ["葱", "番茄 2个", "盐 少许"])
    out = filter_recipes([alt], PROFILE, [Ingredient(name="葱"), Ingredient(name="西红柿")])[0]
    assert out.missing_ingredients == ["洋葱"]
    assert out.matched_ingredients == ["葱", "番茄 2个", "盐 少许"]


def test_final_recommendation_constraints(client):
    body = dict(profile=PROFILE.model_dump(), ingredients=[{"name": "土豆"}],
                combo_mode="补料解锁", exclude_titles=["上一批"], taste_preferences=[])
    r = client.post("/api/v1/recipes/recommend", json=body)
    assert r.status_code == 200
    assert [x["title"] for x in r.json()["recipes"]] == ["土豆烧牛肉"]


@pytest.mark.parametrize("n,excluded,status", [(40, 20, 200), (41, 20, 422), (40, 21, 422)])
def test_request_edges(client, n, excluded, status):
    body = dict(profile=PROFILE.model_dump(), ingredients=[{"name": "土豆"}] * n,
                exclude_titles=[str(i) for i in range(excluded)])
    assert client.post("/api/v1/recipes/recommend", json=body).status_code == status


def test_guard_before_publish(client):
    data = dict(question="怎么做", profile={**PROFILE.model_dump(), "allergens":["花生"], "excluded_foods":["香菜"]})
    answer = client.post("/api/v1/chef/ask", json=data).json()["answer"]
    stream = client.post("/api/v1/chef/ask/stream", json=data).text
    text = "".join(json.loads(x[6:]).get("text", "") for x in stream.splitlines() if x.startswith("data: "))
    assert "花生" not in stream and "香菜" not in stream
    assert text == answer and "先备菜。" in text
    assert stream.count("event: done") == 1
    assert AnswerGuard(PROFILE).feed("分片") == "分片"


def test_shared_rules_and_kb():
    assert not filter_recipes([recipe("炒蛋", ["蛋液"])], PROFILE.model_copy(update={"allergens":["鸡蛋"]}))
    assert (ROOT / "backend/data/recipes_kb.json").read_bytes() == (ROOT / "android/app/src/main/assets/recipes_kb.json").read_bytes()
    kb = load_kb()
    assert len(kb) >= 374
    assert not any(set(r.ingredients) & {"花肉", "角", "香", "文鱼", "冰箱", "擦丝器", "耐热容器", "cm 两段葱段"} for r in kb)
    assert "五花肉" in next(r.ingredients for r in kb if r.title == "回锅肉")
    hits = retrieve_for_recommend([Ingredient(name="西红柿")], PROFILE, combo_mode="补料解锁")
    assert all(h.recipe.title != "糖拌西红柿" for h in hits)


def test_parser_preserves_numeric_names(monkeypatch):
    monkeypatch.syspath_prepend(str(ROOT / "scripts"))
    from build_howtocook_kb import normalize_ingredient_name
    for word in ["五花肉", "三文鱼", "八角", "十三香"]:
        assert normalize_ingredient_name(word) == word
    assert normalize_ingredient_name("两个鸡蛋") == "鸡蛋"


def test_contract_and_android_sample():
    from app.models import RecommendRequest, RecommendResponse
    assert json.loads(TARGET.read_text(encoding="utf-8")) == export()
    sample = json.loads((ROOT / "contracts/fixtures/recommend.json").read_text(encoding="utf-8"))
    RecommendRequest.model_validate(sample["request"])
    RecommendResponse.model_validate(sample["response"])
