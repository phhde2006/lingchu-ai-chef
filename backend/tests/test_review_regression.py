"""Repeatable offline regression cases. No live provider or household credentials."""
import json
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.main import app
from app.models import Ingredient, Recipe, RecipeStep, UserProfile
from app.rag import load_kb, model_source, retrieve_for_recommend
from app.safety import (
    AnswerGuard, _clean_ing_key, _roles, contains_allergen_term, filter_recipes, reconcile_ingredients,
)

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "android/app/src/main/assets"
CASES = json.loads((ROOT / "contracts/fixtures/restrictions.json").read_text("utf-8"))
PROFILE = UserProfile(spice_level="微辣", equipment=["炒锅"], max_minutes=30)
EGG = [Ingredient(name="鸡蛋")]


def dish(title="番茄炒蛋", foods=("番茄", "鸡蛋"), instruction="加入番茄。", minutes=10, gear="炒锅"):
    return Recipe(id="case", title=title, summary="家常", cook_minutes=minutes, difficulty="简单",
                  equipment_used=[gear], calories_kcal=0, match_percent=100, matched_ingredients=list(foods),
                  missing_ingredients=[], substitutions=[],
                  steps=[RecipeStep(id=1, title="烹饪", instruction=instruction, tip="", timer_seconds=None)])


@pytest.mark.parametrize("term,text,blocked", CASES)
def test_shared_restrictions(term, text, blocked):
    profile = PROFILE.model_copy(update={"excluded_foods": [term]})
    assert contains_allergen_term(text, [term]) is blocked
    assert bool(filter_recipes([dish(text, [text], "加热。")], profile)) is not blocked


def test_sentence_guard_holds_partial_alias():
    guard = AnswerGuard(PROFILE.model_copy(update={"allergens": ["西红柿"]}))
    assert guard.feed("放入番") == ""
    result = guard.feed("茄。", final=True)
    assert "番" not in result and "隐藏" in result


def test_old_scores_staples_and_unlisted_ingredients():
    candidate = dish(foods=["鸡蛋", "食用油"])
    beef = dish("烤牛肉", ["牛肉", "盐", "生抽", "老抽", "白糖", "料酒", "食用油"], "加热。")
    checked = filter_recipes([beef, candidate], PROFILE, EGG)
    assert len(checked) == 1 and checked[0].match_percent == 50
    assert checked[0].missing_ingredients == ["番茄"]
    stocked = filter_recipes(checked, PROFILE, EGG + [Ingredient(name="西红柿")])[0]
    assert not stocked.missing_ingredients and stocked.match_percent == 100
    assert filter_recipes([stocked], PROFILE, EGG)[0].match_percent == 50
    assert not filter_recipes([dish("炒蛋", ["鸡蛋"], "喜欢可以加入番茄。")], PROFILE, EGG)[0].missing_ingredients


def test_time_equipment_and_incomplete_menu():
    quick = dict(combo_mode="一人快手")
    assert filter_recipes([dish(minutes=15)], PROFILE, EGG, **quick)
    assert not filter_recipes([dish(minutes=16)], PROFILE, EGG, **quick)
    assert not filter_recipes([dish(gear="烤箱")], PROFILE, EGG)
    assert not filter_recipes([dish(instruction="放入烤箱")], PROFILE, EGG)
    assert not filter_recipes([dish(minutes=45)], PROFILE, EGG)
    assert "汤" in _roles([dish()], "两菜一汤")[1]
    similar = [dish(title=t) for t in ("煎鸡蛋", "滑鸡蛋", "炒鸡蛋")]
    assert "素菜" in _roles(similar, "一荤一素")[1]
    veg = dish("炒青菜", ["青菜"], "下锅。")
    assert not _roles([dish(), veg], "一荤一素")[1]
    assert not _roles([dish(), veg, dish("蛋花汤")], "两菜一汤")[1]


def test_recall_optional_garnish_is_still_checked_and_reference_is_specific():
    def ids(name):
        return [h.recipe.id for h in retrieve_for_recommend([Ingredient(name=name)], PROFILE, top_k=1000)]

    assert ids("包菜") == ids("卷心菜") and ids("包菜")
    basket = EGG + [Ingredient(name="西红柿")]
    hits = retrieve_for_recommend(basket, PROFILE)
    # Soup no longer loses points for 葱. Both tomato and egg dishes rank first.
    assert {h.recipe.id for h in hits[:2]} == {"htc_360", "htc_246"}
    assert hits[0].score == hits[1].score
    assert all(not h.missing_core_ingredients for h in hits[:2])
    assert "htc_360" in model_source(dish(), hits)
    assert "htc_360" not in model_source(dish(foods=["鸡蛋"]), hits)
    assert model_source(dish("其他菜"), hits) == "AI 生成"
    restricted = PROFILE.model_copy(update={"excluded_foods": ["葱"]})
    assert all(h.recipe.id != "htc_360" for h in retrieve_for_recommend(basket, restricted, top_k=500))


def test_home_cards_are_complete_and_resolvable():
    kb = {row.id: row for row in load_kb()}
    rows = json.loads((ASSETS / "home-recipes.json").read_text("utf-8"))
    assert len(rows) == len({row["id"] for row in rows}) == 36 + 147 + 89
    assert len(kb) == 374 + 147 + 89
    for row in rows:
        ref = kb[row["id"]]
        assert ref.title == row["title"] and ref.source_path
        if row["id"].startswith("htc_"):
            assert ref.source_path.startswith("dishes/")
        else:
            assert ref.source_type in ("adapted", "ai_original")
        assert len(row["steps"]) >= 3 and all(s["instruction"].endswith("。") for s in row["steps"])
        available = {_clean_ing_key(raw) for raw in row["matched_ingredients"]}
        recipe = dish(row["title"], row["matched_ingredients"], "，".join(s["instruction"] for s in row["steps"]))
        _, missing, score = reconcile_ingredients(recipe, available)
        assert not missing and score == 100, (row["title"], missing)


def test_readiness_separates_reachability_authorization_and_config(monkeypatch):
    monkeypatch.setenv("AI_CHEF_REQUIRE_TOKEN", "1")
    monkeypatch.setenv("AI_CHEF_LAN_TOKEN", "local-test-only")
    monkeypatch.setenv("AI_CHEF_BASE_URL", "http://127.0.0.1:1/v1")
    monkeypatch.delenv("AI_CHEF_API_KEY", raising=False)
    with TestClient(app) as client:
        assert client.get("/healthz").status_code == 200
        assert client.get("/api/v1/ready").status_code in (401, 403)
        auth = {"x-chef-token": "local-test-only"}
        assert client.get("/api/v1/ready", headers=auth).status_code == 503
        monkeypatch.setenv("AI_CHEF_API_KEY", "fixture-never-sent")
        response = client.get("/api/v1/ready", headers=auth)
        assert response.status_code == 200 and response.json()["status"] == "ready"
        assert "fixture-never-sent" not in response.text
