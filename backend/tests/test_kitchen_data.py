"""Shared food-name, import, and scan regressions. Offline fixtures only."""
from collections import Counter
from io import BytesIO
import json
from pathlib import Path

from fastapi.testclient import TestClient
from PIL import Image

from app.main import app, get_sol_client
from app.models import Ingredient, RecognizedIngredient, RecognitionResult, UserProfile
from app.rag import load_kb, retrieve_for_recommend, format_hits_for_recommend
from app.safety import RULES, _clean_ing_key, clean_recognized

ROOT = Path(__file__).resolve().parents[2]
PROFILE = UserProfile(spice_level="微辣", equipment=["炒锅", "电饭煲"], max_minutes=30)


def test_shared_ingredient_cases():
    cases = json.loads((ROOT / "contracts/fixtures/kitchen-names.json").read_text("utf-8"))
    for raw, expected in cases["keys"]:
        assert _clean_ing_key(raw) == expected, raw
    for x, y in cases["different"]:
        assert _clean_ing_key(x) != _clean_ing_key(y), (x, y)


def test_new_pantry_names_preserve_recognition_review_and_distinct_foods():
    names = ["虾滑", "鸡翅中", "鸡翅", "XO酱", "干贝酱", "百合、肉松", "未知酱料"]
    result = clean_recognized([
        RecognizedIngredient(name=name, category="", needs_review=name == "鸡翅中")
        for name in names
    ])
    assert [item.name for item in result] == names[:5] + ["百合", "肉松", "未知酱料"]
    assert [item.needs_review for item in result] == [False, True, False, False, False, True, True, True]


def test_recognition_postprocess_through_upload():
    seen = []

    class Vision:
        async def structured(self, prompt, message, model, image):
            assert image.startswith("data:image/")
            seen.append(prompt)
            names = ["番茄", "西红柿 2个", "鸡蛋、青椒", "豆腐", "鸡肉或猪肉", "自制酱", "生抽", "老抽", "  "]
            return RecognitionResult(items=[
                RecognizedIngredient(name=x, category="", needs_review=i == 1) for i, x in enumerate(names)
            ])

    stream = BytesIO()
    Image.new("RGB", (160, 120), (95, 120, 80)).save(stream, format="JPEG")
    app.dependency_overrides[get_sol_client] = Vision
    try:
        with TestClient(app) as client:
            res = client.post("/api/v1/ingredients/recognize", files={"image": ("k.jpg", stream.getvalue(), "image/jpeg")})
    finally:
        app.dependency_overrides.pop(get_sol_client, None)
    assert res.status_code == 200, res.text
    assert seen == [RULES["scanPrompt"]]
    data = res.json()["items"]
    assert [x["name"] for x in data] == ["番茄", "鸡蛋", "青椒", "豆腐", "鸡肉或猪肉", "自制酱", "生抽", "老抽"]
    assert [x["needs_review"] for x in data] == [True] * 6 + [False, False]
    typed = [RecognizedIngredient(**item) for item in data]
    assert clean_recognized(typed) == typed
    assert not clean_recognized([])


def test_new_home_cards_and_references_stay_in_sync():
    payload = json.loads((ROOT / "backend/data/recipes_kb.json").read_text("utf-8"))
    cards = json.loads((ROOT / "android/app/src/main/assets/home-recipes.json").read_text("utf-8"))
    ref = {r["id"]: r for r in payload["recipes"]}
    assert len(ref) == len(load_kb()) == payload["count"] == len({r["title"] for r in ref.values()})
    assert Counter(r.get("source_type", "original") for r in ref.values()) == {
        "original": 374, "adapted": 72 + 89, "ai_original": 75
    }
    for card in cards:
        r = ref[card["id"]]
        if "source_type" not in r:
            continue
        assert r["trial"] == "not_tested"
        assert r["quantities"] == "、".join(card["matched_ingredients"])
        assert r["steps_brief"] == "".join(s["instruction"] for s in card["steps"])
        assert set(r["ingredients"] + r["staples"]) == {s.split()[0] for s in card["matched_ingredients"]}
        if r["source_type"] == "adapted":
            assert r["license_status"] == "unspecified"
            if r["id"].startswith("r3_"):
                assert r["parent_id"].startswith("r3_") and r["id"].startswith(r["parent_id"] + "_")
                assert r["source_url"].startswith("https://www.xiachufang.com/recipe/")
                assert r["archive_url"] == f"https://web.archive.org/web/{r['source_version']}/{r['source_url']}"
                assert len(r["source_sha256"]) == 64 and r["source_hash_scope"] == "provided_jsonl_record_no_newline"
            else:
                assert r["parent_id"].startswith("r2_")
                assert r["source_version"] in r["source_url"]
        else:
            assert not r["source_url"] and not r["parent_id"]


def test_matching_is_specific_and_filters_still_apply():
    items = [Ingredient(name="半盒南豆腐"), Ingredient(name="2个鸡蛋")]
    hits = retrieve_for_recommend(items, PROFILE)
    assert hits[0].recipe.title == "嫩豆腐蒸蛋" and not hits[0].missing_core_ingredients
    assert "A-Bowl-of-Home" in format_hits_for_recommend(hits)
    for prof in (PROFILE.model_copy(update={"max_minutes": 10}), PROFILE.model_copy(update={"equipment": ["烤箱"]}),
                 PROFILE.model_copy(update={"allergens": ["大豆"]})):
        assert not any(h.recipe.title == "嫩豆腐蒸蛋" for h in retrieve_for_recommend(items, prof, top_k=999))
    assert any(h.missing_core_ingredients for h in retrieve_for_recommend(items, PROFILE, top_k=999))
    wrong = [Ingredient(name="北豆腐"), Ingredient(name="鸡蛋")]
    found = next(h for h in retrieve_for_recommend(wrong, PROFILE, top_k=999) if h.recipe.title == "嫩豆腐蒸蛋")
    assert found.missing_core_ingredients == ["嫩豆腐"]


def test_batch03_matches_with_small_or_unknown_amounts_and_rechecks_gear():
    from app.models import Recipe
    from app.safety import filter_recipes, is_default_pantry_staple

    path = ROOT / "android/app/src/main/assets/home-recipes.json"
    cards = [x for x in json.loads(path.read_text("utf-8")) if x["id"].startswith("r3_")]
    assert len(cards) == 89
    for card in cards:
        r = Recipe.model_validate(dict(card, match_percent=0, missing_ingredients=[],
                                       calories_kcal=0, substitutions=[], steps=[
            dict(s, tip=s.get("tip", ""), timer_seconds=s.get("timer_seconds")) for s in card["steps"]]))
        items = [Ingredient(name=_clean_ing_key(x), amount="少许") for x in r.matched_ingredients
                 if not is_default_pantry_staple(x, r.title)]
        p = PROFILE.model_copy(update={"max_minutes": r.cook_minutes, "equipment": r.equipment_used})
        hits = retrieve_for_recommend(items, p, top_k=1000)
        hit = next(x for x in hits if x.recipe.id == r.id)
        assert not hit.missing_core_ingredients, r.title
        got, = filter_recipes([r], p, items)
        assert got.match_percent == 100 and got.missing_ingredients == [], r.title
        less = filter_recipes([r], p, items[1:])
        if len(items) > 1:
            assert [_clean_ing_key(x) for x in less[0].missing_ingredients] == [items[0].name], r.title
        else:
            assert not less
        for limit in ({"max_minutes": r.cook_minutes - 1}, {"equipment": ["空气炸锅"]},
                      {"excluded_foods": [items[0].name]}):
            blocked = p.model_copy(update=limit)
            assert not filter_recipes([r], blocked, items), (r.title, limit)
            assert all(h.recipe.id != r.id for h in retrieve_for_recommend(items, blocked, top_k=1000))


def test_batch03_keep_forms_apart_and_handle_names_in_context():
    from app.safety import contains_allergen_term
    for a, b in (("1盘花甲", "蛤蜊"), ("马蹄", "荸荠"), ("木薯淀粉", "木薯粉"), ("味增", "味噌")):
        assert _clean_ing_key(a) == _clean_ing_key(b)
    for a, b in (("鱿鱼", "干鱿鱼"), ("番茄", "番茄酱"), ("罗勒", "罗勒酱"),
                 ("南瓜", "贝贝南瓜"), ("玉米", "玉米笋"), ("金枪鱼", "金枪鱼罐头")):
        assert _clean_ing_key(a) != _clean_ing_key(b)
    assert not contains_allergen_term("原味蒸贝贝南瓜", ["海鲜"])
    for word in ("贝贝南瓜配扇贝", "贝贝南瓜配青口", "贝贝南瓜海参汤"):
        assert contains_allergen_term(word, ["海鲜"])
    assert contains_allergen_term("谷朊粉", ["小麦"])
    assert contains_allergen_term("松子炒玉米", ["坚果"])
