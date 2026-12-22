import base64
from io import BytesIO

import pytest
from fastapi.testclient import TestClient
from PIL import Image

from app.config import load_settings, validate_server_bind
from app.errors import ServiceError
from app.image_utils import image_to_data_url
from app.main import app
from app.models import Ingredient, Recipe, RecipeStep, Substitution, UserProfile
from app.safety import contains_allergen_term, filter_recipes
from app.sol_client import RECOMMEND_SCHEMA, RECOGNIZE_SCHEMA, extract_output_text, iter_sse_frames


def _assert_strict_schema(node: dict):
    if not isinstance(node, dict):
        return
    if node.get("type") == "object":
        assert node.get("additionalProperties") is False
        props = node.get("properties", {})
        req = set(node.get("required", []))
        assert set(props.keys()) == req
        for v in props.values():
            _assert_strict_schema(v)
    elif node.get("type") == "array" and "items" in node:
        _assert_strict_schema(node["items"])


def test_strict_json_schemas():
    _assert_strict_schema(RECOGNIZE_SCHEMA["schema"])
    _assert_strict_schema(RECOMMEND_SCHEMA["schema"])


def test_extract_output_text_skips_reasoning_item():
    sample = {
        "output": [
            {"type": "reasoning", "summary": [], "encrypted_content": "abc"},
            {
                "type": "message",
                "content": [
                    {"type": "output_text", "text": '{"items": []}'},
                ],
            },
        ]
    }
    assert extract_output_text(sample) == '{"items": []}'
    with pytest.raises(ServiceError):
        extract_output_text(["not-a-dict"])


def test_iter_sse_frames_multiline_and_reset():
    lines = [
        "event: response.output_text.delta",
        'data: {"type":"response.output_text.delta",',
        'data: "delta":"先炒蛋"}',
        "",
        'data: {"type":"response.completed"}',
        "",
    ]
    frames = iter_sse_frames(lines)
    assert len(frames) == 2
    assert frames[0][0] == "response.output_text.delta"
    assert '"delta":"先炒蛋"' in frames[0][1]
    assert frames[1][0] == ""


def test_pairwise_config_and_https_enforcement(monkeypatch: pytest.MonkeyPatch):
    monkeypatch.setenv("AI_CHEF_BASE_URL", "https://example.com/v1")
    monkeypatch.delenv("AI_CHEF_API_KEY", raising=False)
    with pytest.raises(ServiceError):
        load_settings()

    monkeypatch.setenv("AI_CHEF_BASE_URL", "http://example.com/v1")
    monkeypatch.setenv("AI_CHEF_API_KEY", "sk-test-1234567890")
    with pytest.raises(ServiceError):
        load_settings()

    monkeypatch.setenv("AI_CHEF_BASE_URL", "http://127.0.0.1:18080/v1")
    s = load_settings()
    assert s.base_url == "http://127.0.0.1:18080/v1"

    with pytest.raises(RuntimeError):
        validate_server_bind("0.0.0.0", "")
    validate_server_bind("0.0.0.0", "secure_token_123456")


def test_image_to_data_url_resizes_and_orients():
    buf = BytesIO()
    Image.new("RGBA", (2560, 1440), (220, 60, 40, 255)).save(buf, format="PNG")
    url = image_to_data_url(buf.getvalue())
    assert url.startswith("data:image/jpeg;base64,")
    raw = base64.b64decode(url.split(",", 1)[1])
    with Image.open(BytesIO(raw)) as out:
        assert out.format == "JPEG"
        assert max(out.size) == 1280


def test_image_to_data_url_rejects_corrupt_bytes():
    with pytest.raises(ServiceError) as exc_info:
        image_to_data_url(b"not-an-image")
    assert exc_info.value.status == 400
    assert exc_info.value.detail.code == "invalid_image"


def test_safety_allergen_boundaries_and_false_positives():
    # 1. egg 不误杀 eggplant；鱼 不误杀 鱼香茄子；shellfish 必须拦截 虾仁
    profile = UserProfile(
        allergens=["egg", "shellfish"],
        excluded_foods=["鱼", "香菜"],
        spice_level="微辣",
        cuisines=["家常菜"],
        goals=["美味均衡"],
        equipment=["炒锅"],
        max_minutes=30,
    )
    yuxiang_eggplant = Recipe(
        id="ok1",
        title="鱼香茄子 (Braised Eggplant)",
        summary="经典酸甜微辣下饭素菜",
        cook_minutes=15,
        difficulty="简单",
        equipment_used=["炒锅"],
        calories_kcal=220,
        match_percent=10,
        matched_ingredients=["茄子 2根"],
        missing_ingredients=["红椒", "蒜末"],
        substitutions=[
            Substitution(missing="红椒", substitute="香菜", note="违规替代应被移除"),
            Substitution(missing="红椒", substitute="青椒", note="安全替代"),
            Substitution(missing="蒜末", substitute="葱花", note="调味不补买"),
        ],
        steps=[RecipeStep(id=1, title="烧茄子", instruction="下茄子翻炒入味", tip="少油更健康", timer_seconds=120)],
    )
    shrimp_dish = Recipe(
        id="bad_shrimp",
        title="清炒虾仁",
        summary="鲜嫩",
        cook_minutes=8,
        difficulty="简单",
        equipment_used=["炒锅"],
        calories_kcal=180,
        match_percent=100,
        matched_ingredients=["虾仁"],
        missing_ingredients=[],
        substitutions=[],
        steps=[RecipeStep(id=1, title="快炒", instruction="下虾仁变色出锅", tip="", timer_seconds=60)],
    )
    res = filter_recipes(
        [yuxiang_eggplant, shrimp_dish],
        profile,
        available_ingredients=[Ingredient(name="茄子", amount="2根")],
    )
    assert len(res) == 1
    assert res[0].id == "ok1"
    assert res[0].match_percent == 50
    assert res[0].missing_ingredients == ["红椒"]
    assert [s.substitute for s in res[0].substitutions] == ["青椒"]
    assert contains_allergen_term("建议加一点花生酱提香", ["花生"]) is True
    assert contains_allergen_term("roasted eggplant", ["egg"]) is False

    # 2. 食用油、干辣椒等默认常备调料自动归入 matched_ingredients，不出现在 missing_ingredients
    cabbage = Recipe(
        id="ok_staple",
        title="炝炒包菜",
        summary="脆爽开胃",
        cook_minutes=8,
        difficulty="简单",
        equipment_used=["炒锅"],
        calories_kcal=160,
        match_percent=50,
        matched_ingredients=["包菜"],
        missing_ingredients=["食用油 2勺", "干辣椒 3个", "盐", "蒜瓣"],
        substitutions=[],
        steps=[RecipeStep(id=1, title="爆香快炒", heat="中大火", instruction="炒匀出锅", tip="", timer_seconds=60)],
    )
    staple_res = filter_recipes(
        [cabbage],
        UserProfile(
            allergens=[],
            excluded_foods=[],
            spice_level="微辣",
            cuisines=["家常菜"],
            goals=["美味均衡"],
            equipment=["炒锅"],
            max_minutes=30,
        ),
        available_ingredients=[Ingredient(name="包菜")],
    )
    assert len(staple_res) == 1
    assert staple_res[0].missing_ingredients == []
    assert staple_res[0].match_percent == 100
    assert "蒜瓣" in staple_res[0].matched_ingredients
    assert "食用油 2勺" in staple_res[0].matched_ingredients
    assert "干辣椒 3个" in staple_res[0].matched_ingredients


def test_rag_kb_loading_partial_matches_and_allergen_safety():
    from app.rag import load_kb, retrieve_for_chef_ask, retrieve_for_recommend

    kb = load_kb()
    assert len(kb) >= 300

    profile = UserProfile(
        allergens=["花生"],
        excluded_foods=[],
        spice_level="微辣",
        cuisines=["家常菜"],
        goals=["美味均衡"],
        equipment=["炒锅"],
        max_minutes=30,
    )
    hits = retrieve_for_recommend(
        ingredients=[Ingredient(name="鸡蛋"), Ingredient(name="土豆")],
        profile=profile,
        combo_mode="随心单菜",
        taste_preferences=["口味:酸甜", "做法:快炒"],
        top_k=610,
    )
    assert len(hits) >= 1
    assert all(h.matched_ingredients for h in hits)
    assert any(not h.missing_core_ingredients for h in hits)
    assert any(len(h.missing_core_ingredients) >= 3 for h in hits)
    assert all("花生" not in h.recipe.title for h in hits)

    # 显式忌口「鱼香茄子」不得被惯用语豁免，耗油异写不得绕过海鲜过敏原
    assert contains_allergen_term("鱼香茄子", ["鱼香茄子"]) is True
    assert contains_allergen_term("浇一勺耗油提鲜", ["海鲜"]) is True

    chef_hits = retrieve_for_chef_ask("西红柿炒鸡蛋怎么更嫩", "西红柿炒鸡蛋", profile)
    assert len(chef_hits) >= 1


def test_lan_token_and_body_size_and_validation_guards(monkeypatch: pytest.MonkeyPatch):
    # Resolve the dependency locally before FastAPI validates the invalid bodies.
    monkeypatch.setenv("AI_CHEF_BASE_URL", "http://127.0.0.1:1/v1")
    monkeypatch.setenv("AI_CHEF_API_KEY", "fixture-never-sent")
    client = TestClient(app)

    # 1. healthz 正常
    r = client.get("/healthz")
    assert r.status_code == 200
    assert r.json()["model"] == "gpt-6.2-sol"

    # 2. 空食材与空白提问被 422 拦截（不触发上游模型）
    empty_ing = client.post(
        "/api/v1/recipes/recommend",
        json={
            "ingredients": [],
            "profile": {
                "allergens": [],
                "excluded_foods": [],
                "spice_level": "微辣",
                "cuisines": [],
                "goals": [],
                "equipment": ["炒锅"],
                "max_minutes": 30,
            },
        },
    )
    assert empty_ing.status_code == 422

    blank_q = client.post("/api/v1/chef/ask", json={"question": "   "})
    assert blank_q.status_code == 422

    # 3. JSON 超出 256 KiB 返回 413
    oversized = "a" * (270 * 1024)
    too_big = client.post("/api/v1/chef/ask", content=oversized, headers={"Content-Type": "application/json"})
    assert too_big.status_code == 413
    assert too_big.json()["error"]["code"] == "payload_too_large"

    # 4. 开启 Token 要求时无头返回 401，带正确头通过鉴权层进入后续校验
    monkeypatch.setenv("AI_CHEF_REQUIRE_TOKEN", "1")
    monkeypatch.setenv("AI_CHEF_LAN_TOKEN", "my_lan_secret_token_999")
    no_tok = client.post("/api/v1/chef/ask", json={"question": "你好"})
    assert no_tok.status_code == 401
    # 非 ASCII 原始字节 Token 请求头必须安全返回 401 而非 500 TypeError
    non_ascii_tok = client.post(
        "/api/v1/chef/ask",
        json={"question": "你好"},
        headers=[(b"x-chef-token", b"\xe4\xb8\xad\xe6\x96\x87")],
    )
    assert non_ascii_tok.status_code == 401
    bad_tok = client.post(
        "/api/v1/chef/ask",
        json={"question": "   "},
        headers={"X-Chef-Token": "my_lan_secret_token_999"},
    )
    assert bad_tok.status_code == 422


def test_describe_preference_match_and_recommend_route_backfills_preference_match():
    from app.main import get_sol_client
    from app.models import RecommendationResult
    from app.rag import describe_preference_match

    sample_recipe = Recipe(
        id="r1",
        title="番茄炒蛋",
        summary="经典酸甜下饭家常菜",
        cook_minutes=10,
        difficulty="简单",
        equipment_used=["炒锅"],
        calories_kcal=260,
        match_percent=90,
        matched_ingredients=["鸡蛋", "西红柿"],
        missing_ingredients=[],
        substitutions=[],
        steps=[RecipeStep(id=1, title="滑炒鸡蛋", heat="中大火", instruction="快炒出锅", tip="嫩滑", timer_seconds=45)],
    )

    assert describe_preference_match(sample_recipe, ["口味:酸甜", "做法:快炒"]) == "贴合偏爱 · 酸甜 / 快炒"
    assert describe_preference_match(sample_recipe, ["口味:酸甜"]) == "贴合偏爱 · 酸甜"
    assert describe_preference_match(sample_recipe, ["口味:麻辣", "做法:烘烤"]) == ""
    assert describe_preference_match(sample_recipe, []) == ""

    class FakeSolClient:
        async def structured(self, developer_prompt, user_text, model_cls, image=None):
            return RecommendationResult(recipes=[sample_recipe])

    app.dependency_overrides[get_sol_client] = lambda: FakeSolClient()
    client = TestClient(app)
    try:
        resp = client.post(
            "/api/v1/recipes/recommend",
            json={
                "ingredients": [{"name": "鸡蛋"}, {"name": "西红柿"}],
                "profile": {
                    "allergens": [],
                    "excluded_foods": [],
                    "spice_level": "微辣",
                    "cuisines": ["家常菜"],
                    "goals": ["美味均衡"],
                    "equipment": ["炒锅"],
                    "max_minutes": 30,
                },
                "combo_mode": "随心单菜",
                "exclude_titles": [],
                "taste_preferences": ["口味:酸甜", "做法:快炒"],
            },
        )
        assert resp.status_code == 200
        data = resp.json()
        assert len(data["recipes"]) == 1
        rec = data["recipes"][0]
        assert rec["preference_match"] == "贴合偏爱 · 酸甜 / 快炒"
        assert "HowToCook" in rec["rag_source"]
    finally:
        app.dependency_overrides.clear()
