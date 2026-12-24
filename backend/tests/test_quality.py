import json
from contextlib import asynccontextmanager
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.main import app, get_sol_client
from app.models import Ingredient, Recipe, RecipeStep, RecommendationResult, UserProfile
from app.rag import custom_recipe_rank, load_kb, retrieve_for_recommend
from app.safety import RULES, AnswerGuard, filter_recipes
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


def test_aromatics_are_neutral_but_still_checked_and_preserved():
    garnishes = ["葱花 2克", "姜片 3片", "蒜末 1勺", "白胡椒粒", "韩式辣椒酱", "花生油"]
    dish = recipe("辣椒炒肉", ["猪肉", "青椒"], garnishes)
    basket = [Ingredient(name=n) for n in ("猪肉", "青椒")]
    extras = [Ingredient(name=n) for n in garnishes]
    result, = filter_recipes([dish], PROFILE, basket)
    assert result.match_percent == 100 and result.missing_ingredients == []
    assert result.matched_ingredients == ["猪肉", "青椒", *garnishes]
    assert filter_recipes([dish], PROFILE, basket + extras) == [result]
    assert filter_recipes([dish], PROFILE, basket[:1])[0].match_percent == 50
    assert not filter_recipes([dish], PROFILE, extras)
    for term in ("大蒜", "葱", "姜", "花生"):
        assert not filter_recipes([dish], PROFILE.model_copy(update={"allergens": [term]}), basket)
    for veg in ("洋葱", "蒜苗", "青蒜", "蒜苔", "蒜薹", "球茎茴香", "吉利丁片", "酵母"):
        checked, = filter_recipes([recipe("配菜", ["猪肉"], [veg])], PROFILE, basket)
        assert checked.missing_ingredients == [veg] and checked.match_percent == 50


def test_step_only_aromatics_keep_their_labels_without_changing_the_score():
    dish = recipe()
    dish.steps[0].instruction = "加入蒜末，撒入葱花。"
    basket = [Ingredient(name=n) for n in ("土豆", "牛肉")]
    checked, = filter_recipes([dish], PROFILE, basket)
    assert checked.matched_ingredients == ["土豆", "牛肉", "蒜末", "葱花"]
    assert checked.match_percent == 100 and not checked.missing_ingredients


def test_garlic_dish_and_retrieval_use_the_same_roles():
    garlic = [Ingredient(name="大蒜")]
    dishes = [recipe("香煎蒜瓣", ["大蒜 12瓣", "清水", "生抽"])]
    assert not filter_recipes(dishes, PROFILE, [])
    assert filter_recipes(dishes, PROFILE, garlic)[0].missing_ingredients == []
    assert [h.recipe.title for h in retrieve_for_recommend(garlic, PROFILE)] == ["香煎蒜瓣"]
    basket = [Ingredient(name="猪肉"), Ingredient(name="青椒")]

    def pork(items):
        return next(h for h in retrieve_for_recommend(items, PROFILE, top_k=610) if h.recipe.title == "辣椒炒肉")

    assert pork(basket) == pork(basket + garlic)
    # The original KB specifies a cut; the offline household card uses generic pork.
    assert pork(basket).missing_core_ingredients == ["猪瘦肉"]
    assert not pork([Ingredient(name="猪瘦肉"), basket[1]]).missing_core_ingredients


def test_amount_is_guidance_only_for_matching_and_shopping(client, monkeypatch):
    # Even if the model treats a reference portion as missing, use the actual basket.
    async def misclassified(self, prompt, user_text, model_cls):
        assert RULES["recipeAmountPrompt"] in prompt
        assert "缺几种都可推荐" in prompt and "补料解锁" not in prompt + user_text
        assert "约2人份" in prompt and "无需用户报克数" in prompt
        return RecommendationResult(recipes=[recipe("青椒鸡丁", ["青椒 2个"], ["鸡胸肉 200克"])])

    monkeypatch.setattr(FakeClient, "structured", misclassified)
    pepper = Ingredient(name="青椒", amount="1个")
    endpoint = "/api/v1/recipes/recommend"
    body = dict(profile=PROFILE.model_dump(), ingredients=[pepper.model_dump()])
    baseline = retrieve_for_recommend([pepper, Ingredient(name="鸡胸肉")], PROFILE)
    assert any(hit.recipe.source_type in {"original", "adapted"} and not hit.missing_core_ingredients for hit in baseline)
    all_hits = retrieve_for_recommend([pepper, Ingredient(name="鸡胸肉")], PROFILE, top_k=610)
    assert any(hit.recipe.title == "青椒鸡丁" and not hit.missing_core_ingredients for hit in all_hits)
    for amount in (None, "少许", "80克", "500克"):
        chicken = Ingredient(name="鸡胸肉", amount=amount)
        assert retrieve_for_recommend([pepper, chicken], PROFILE) == baseline
        body["ingredients"] = [pepper.model_dump(), chicken.model_dump()]
        response = client.post(endpoint, json=body)
        assert response.status_code == 200
        item, = response.json()["recipes"]
        assert (item["match_percent"], item["missing_ingredients"]) == (100, [])
        legacy = client.post(endpoint, json={**body, "combo_mode": "补料解锁"}).json()
        assert legacy["recipes"] == [item]
    body["ingredients"] = [pepper.model_dump()]
    item, = client.post(endpoint, json=body).json()["recipes"]
    assert (item["match_percent"], item["missing_ingredients"]) == (50, ["鸡胸肉 200克"])


def test_final_recommendation_constraints(client):
    body = dict(profile=PROFILE.model_dump(), ingredients=[{"name": "土豆"}],
                combo_mode="随心单菜", exclude_titles=["上一批"], taste_preferences=[])
    r = client.post("/api/v1/recipes/recommend", json=body)
    assert r.status_code == 200
    results = r.json()["recipes"]
    assert [(x["title"], x["match_percent"]) for x in results] == [("缺三", 25), ("土豆丝", 100), ("土豆烧牛肉", 50)]
    assert results[0]["missing_ingredients"] == ["牛肉", "洋葱", "青椒"]


def test_custom_recipe_rank_prefers_traditional_and_demotes_mismatched_method(client, monkeypatch):
    bad_braised = recipe("红烧排骨", ["排骨"], [])
    bad_braised.steps[0].instruction = "清水焯水加盐出锅。"
    normal_dish = recipe("家常炒土豆", ["土豆"], [])
    normal_dish.steps[0].instruction = "热油翻炒土豆至断生。"
    tomato_egg = recipe("西红柿炒鸡蛋", ["西红柿", "鸡蛋"], [])
    tomato_egg.steps[0].instruction = "热油翻炒鸡蛋与西红柿。"

    basket = [Ingredient(name=n) for n in ("排骨", "土豆", "西红柿", "鸡蛋")]
    rag_hits = retrieve_for_recommend(basket, PROFILE, top_k=6)
    assert custom_recipe_rank(bad_braised, rag_hits) == -1
    assert custom_recipe_rank(normal_dish, rag_hits) == 0
    assert custom_recipe_rank(tomato_egg, rag_hits) == 1

    async def fake_structured(self, prompt, user_text, model_cls):
        return RecommendationResult(recipes=[bad_braised, normal_dish, tomato_egg])

    monkeypatch.setattr(FakeClient, "structured", fake_structured)
    r = client.post("/api/v1/recipes/recommend", json=dict(
        profile=PROFILE.model_dump(),
        ingredients=[i.model_dump() for i in basket],
        combo_mode="随心单菜",
        exclude_titles=[],
        taste_preferences=[],
    ))
    assert r.status_code == 200
    assert [x["title"] for x in r.json()["recipes"]] == ["西红柿炒鸡蛋", "家常炒土豆", "红烧排骨"]


def test_coverage_before_missing_count_and_seasonings():
    basket = [Ingredient(name=name) for name in ("土豆", "青椒", "洋葱")]
    choices = [
        recipe("缺一", ["土豆"], ["鸡蛋"]),
        recipe("缺二", ["土豆", "青椒", "洋葱"], ["牛肉", "胡萝卜", "大蒜"]),
        recipe("两样齐", ["土豆", "青椒"]),
        recipe("只中调味", ["大蒜"], ["鸡蛋"]),
    ]
    result = filter_recipes(choices, PROFILE, basket)
    assert [(r.title, r.match_percent) for r in result] == [("两样齐", 100), ("缺二", 60), ("缺一", 50)]
    assert result[1].missing_ingredients == ["牛肉", "胡萝卜"]
    assert result == filter_recipes(choices, PROFILE, basket + [Ingredient(name="蒜")])
    assert len(filter_recipes(choices, PROFILE.model_copy(update={"allergens": ["牛肉"]}), basket)) == 2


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
    hits = retrieve_for_recommend([Ingredient(name="西红柿")], PROFILE, top_k=610)
    assert any(not h.missing_core_ingredients for h in hits)
    assert any(len(h.missing_core_ingredients) >= 2 for h in hits)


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
