import asyncio
import json

import httpx
import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.main import app, get_sol_client
from app.models import DishIdeas, DishSearchRequest, Recipe, SearchRecipes
from app.search import SEARCH_RULES, candidates, finish, prepare, references
from app.sol_client import SolClient

BASE = "/api/v1/recipes/search/"
BASE_SEARCH = {"query": "香辣", "ingredients": [], "profile": {"spice_level": "微辣", "max_minutes": 30}}


def idea(main):
    return dict(title="香辣" + main, main=main, method="干辣椒炒香", reason="香辣入味")


def dish(main):
    return dict(id="香辣" + main, title="香辣" + main, summary="约2人份 · 香辣", difficulty="简单", cook_minutes=16,
                equipment_used=["炒锅"], calories_kcal=200, match_percent=100,
                matched_ingredients=[main + " 300克", "干辣椒", "蒜"], missing_ingredients=[], substitutions=[],
                steps=[dict(id=1, title="炒香", instruction="小火炒香干辣椒和蒜", heat="小火", tip="闻香", timer_seconds=15),
                       dict(id=2, title="翻炒", instruction=f"下入{main}翻炒至熟", heat="中火", tip="翻匀", timer_seconds=None)])


@pytest.fixture()
def offline():
    calls = []

    class Fake:
        async def structured(self, prompt, text, model_cls, image=None):
            payload = json.loads(text)
            calls.append((prompt, payload))
            if model_cls is DishIdeas:
                return DishIdeas(ideas=[idea(x) for x in ("虾", "大虾", "排骨", "鸡爪")])
            assert model_cls is SearchRecipes
            return SearchRecipes(recipes=[dish(i["main"]) for i in payload["ideas"]])

    app.dependency_overrides[get_sol_client] = Fake
    try:
        yield TestClient(app), calls
    finally:
        app.dependency_overrides.pop(get_sol_client, None)


def test_search_without_basket_and_recommend_still_requires_one(offline):
    client, calls = offline
    res = client.post(BASE + "ideas", json=BASE_SEARCH)
    assert res.status_code == 200
    ideas = res.json()["ideas"]
    assert [x["title"] for x in ideas] == ["香辣虾", "香辣排骨", "香辣鸡爪"]
    res = client.post(BASE + "generate", json={"search": BASE_SEARCH, "ideas": ideas})
    assert res.status_code == 200
    cards = res.json()["recipes"]
    assert len(cards) == 3 and all(r["rag_source"] == "AI 生成" for r in cards)
    assert all(r["match_percent"] == 0 and len(r["missing_ingredients"]) == 1 for r in cards)
    assert len(calls) == 2 and calls[1][1]["ideas"] == ideas
    from app.safety import RULES
    assert RULES["recipeStepPrompt"] in calls[1][0]
    assert cards[0]["steps"][0]["timer_seconds"] == 15
    assert cards[0]["steps"][1]["timer_seconds"] is None
    assert client.post("/api/v1/recipes/recommend", json={"ingredients": [], "profile": BASE_SEARCH["profile"]}).status_code == 422


def test_missing_optional_timing_does_not_discard_a_model_recipe():
    row = dish("虾")
    step = row["steps"][1]
    step.pop("timer_seconds")
    step.pop("tip")
    result = Recipe.model_validate(row)
    assert result.steps[1].timer_seconds is None
    assert result.steps[1].tip == ""
    assert "timer_seconds" in result.model_dump()["steps"][1]


def test_specific_dish_and_scope_do_not_leak(offline):
    client, calls = offline
    specific = client.post(BASE + "ideas", json={**BASE_SEARCH, "query": "香辣排骨"}).json()["ideas"]
    assert specific == [idea("排骨")]
    search = DishSearchRequest.model_validate({**BASE_SEARCH, "query": "香辣排骨"})
    stew = dict(idea("排骨"), title="土豆炖排骨", method="干辣椒提香")
    assert not candidates(search, DishIdeas(ideas=[stew]).ideas)
    body = {**BASE_SEARCH, "query": "香辣，不要虾"}
    assert client.post(BASE + "ideas", json=body).json()["ideas"] == [idea("排骨"), idea("鸡爪")]
    assert "虾" in calls[-1][1]["profile"]["excluded_foods"]
    blocked = {**BASE_SEARCH, "profile": {**BASE_SEARCH["profile"], "allergens": ["虾"]}}
    count = len(calls)
    res = client.post(BASE + "generate", json={"search": blocked, "ideas": [idea("虾")]})
    assert res.json()["recipes"] == [] and len(calls) == count
    assert client.post(BASE + "ideas", json=BASE_SEARCH).json()["ideas"][0] == idea("虾")


def test_input_limits_and_mismatched_dish(offline):
    client, calls = offline
    for q in ("  ", "菜" * 81):
        assert client.post(BASE + "ideas", json={**BASE_SEARCH, "query": q}).status_code == 422
    for ideas in ([], [idea("排骨")] * 4):
        assert client.post(BASE + "generate", json={"search": BASE_SEARCH, "ideas": ideas}).status_code == 422
    assert not calls
    s = prepare(DishSearchRequest.model_validate({**BASE_SEARCH, "query": "香辣，别放花生"}))
    ideas = candidates(s, DishIdeas(ideas=[idea("虾")]).ideas)
    for changes in ({"title": "蒜蓉虾"}, {"id": "其他菜"}, {"steps": []}, {"cook_minutes": 60},
                    {"matched_ingredients": ["土豆", "辣椒"]}, {"summary": "花生油炒香"},
                    {"matched_ingredients": ["虾"], "steps": [dict(dish("虾")["steps"][1], instruction="蒸虾")]}):
        assert not finish(s, ideas, [Recipe.model_validate({**dish("虾"), **changes})], [])


def test_same_dish_reference_and_seasonings_are_rechecked():
    s = DishSearchRequest.model_validate({**BASE_SEARCH, "ingredients": [{"name": "鸡爪"}]})
    items = DishIdeas(ideas=[dict(idea("鸡爪"), title="香辣鸡爪煲")]).ideas
    refs = references(s, items)
    assert [h.recipe.id for h in refs] == ["htc_207"]
    row = dish("鸡爪")
    row.update(id="香辣鸡爪煲", title="香辣鸡爪煲", rag_source="fake")
    row["matched_ingredients"].extend(refs[0].missing_core_ingredients)
    result = finish(s, items, [Recipe.model_validate(row)], refs)[0]
    assert result.rag_source.endswith("#htc_207") and result.rag_source.startswith("AI 生成")
    assert "蒜" not in result.missing_ingredients


def test_model_schema_and_one_bad_row_does_not_discard_the_batch():
    outputs = [dict(ideas=[{"wrong": True}, idea("虾")]), dict(recipes=[dish("虾"), {"steps": []}])]
    formats = []

    def reply(req):
        formats.append(json.loads(req.content)["text"]["format"])
        content = json.dumps(outputs.pop(0), ensure_ascii=False)
        return httpx.Response(200, json={"output": [{"type": "message", "content": [{"type": "output_text", "text": content}]}]})

    async def exercise():
        async with httpx.AsyncClient(transport=httpx.MockTransport(reply)) as http:
            client = SolClient(Settings("https://test.invalid/v1", "fixture"), http)
            assert len((await client.structured("test", "{}", DishIdeas)).ideas) == 1
            assert len((await client.structured("test", "{}", SearchRecipes)).recipes) == 1

    asyncio.run(exercise())
    assert formats[0] == SEARCH_RULES["ideasFormat"] and "recipes" in formats[1]["schema"]["properties"]
