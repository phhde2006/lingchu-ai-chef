"""灵厨后端轻量食谱 RAG 检索引擎（HowToCook 和独立标注的家庭配方）。"""

from __future__ import annotations

import json
import re
from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path

from app.models import Ingredient, Recipe, UserProfile
from app.safety import GEAR, RULES, _clean_ing_key, _matcher, is_default_pantry_staple, normalize

KB_PATH = Path(__file__).resolve().parent.parent / "data" / "recipes_kb.json"


@dataclass(frozen=True)
class KbRecipe:
    id: str
    title: str
    category: str
    difficulty: str
    ingredients: tuple[str, ...]
    staples: tuple[str, ...]
    flavors: tuple[str, ...]
    methods: tuple[str, ...]
    summary: str
    quantities: str
    steps_brief: str
    optional_ingredients: tuple[str, ...] = ()
    source_path: str = ""
    source_type: str = "original"
    source_name: str = "HowToCook"
    cook_minutes: int | None = None
    equipment_used: tuple[str, ...] = ()


@dataclass(frozen=True)
class RagHit:
    recipe: KbRecipe
    score: float
    matched_ingredients: list[str]
    missing_core_ingredients: list[str]


@lru_cache(maxsize=1)
def load_kb() -> tuple[KbRecipe, ...]:
    if not KB_PATH.exists():
        return ()
    try:
        raw = json.loads(KB_PATH.read_text(encoding="utf-8"))
        out: list[KbRecipe] = []
        for item in raw.get("recipes", []):
            out.append(
                KbRecipe(
                    id=str(item.get("id", "")),
                    title=str(item.get("title", "")),
                    category=str(item.get("category", "家常菜")),
                    difficulty=str(item.get("difficulty", "简单")),
                    ingredients=tuple(item.get("ingredients", [])),
                    staples=tuple(item.get("staples", [])),
                    flavors=tuple(item.get("flavors", [])),
                    methods=tuple(item.get("methods", [])),
                    summary=str(item.get("summary", "")),
                    quantities=str(item.get("quantities", "")),
                    steps_brief=str(item.get("steps_brief", "")),
                    optional_ingredients=tuple(item.get("optional_ingredients", [])),
                    source_path=str(item.get("source_path", "")),
                    source_type=item.get("source_type", "original"),
                    source_name=item.get("source_name", "HowToCook"),
                    cook_minutes=item.get("cook_minutes"),
                    equipment_used=tuple(item.get("equipment_used", [])),
                )
            )
        return tuple(out)
    except Exception:
        return ()


def _ing_match(a: str, b: str) -> bool:
    al, bl = _clean_ing_key(a), _clean_ing_key(b)
    if not al or not bl:
        return False
    return al == bl


def _is_safe(kb: KbRecipe, blocked_fn) -> bool:
    fields = [
        kb.title,
        kb.summary,
        kb.category,
        *kb.flavors,
        *kb.methods,
        *kb.ingredients,
        *kb.staples,
        *kb.optional_ingredients,
        kb.quantities,
        kb.steps_brief,
    ]
    return not any(blocked_fn(f) for f in fields)


@lru_cache(maxsize=1024)
def _required(kb: KbRecipe) -> tuple[tuple[str, str], ...]:
    keys = {}
    for item in kb.ingredients:
        if item not in kb.optional_ingredients and not is_default_pantry_staple(item, kb.title):
            keys.setdefault(_clean_ing_key(item), item)
    return tuple(keys.items())


def retrieve_for_recommend(
    ingredients: list[Ingredient],
    profile: UserProfile,
    combo_mode: str | None = None,
    exclude_titles: list[str] | None = None,
    taste_preferences: list[str] | None = None,
    top_k: int = 6,
) -> list[RagHit]:
    kb_list = load_kb()
    if not kb_list or not ingredients or top_k <= 0:
        return []

    blocked = _matcher([*profile.allergens, *profile.excluded_foods])
    user_ings = {_clean_ing_key(i.name) for i in ingredients if i.name.strip()}
    excl = {normalize(t) for t in (exclude_titles or []) if normalize(t)}

    pref_flavors: set[str] = set()
    pref_methods: set[str] = set()
    pref_ings: set[str] = set()
    for token in taste_preferences or []:
        if token.startswith("口味:"):
            pref_flavors.add(token[3:])
        elif token.startswith("做法:"):
            pref_methods.add(token[3:])
        elif token.startswith("食材:"):
            pref_ings.add(token[3:])
        else:
            pref_flavors.add(token)

    limit = min(15, profile.max_minutes) if combo_mode == "一人快手" else profile.max_minutes
    owned = {GEAR.get(s.strip().lower(), s.strip()) for s in profile.equipment}
    hits: list[RagHit] = []
    for kb in kb_list:
        if normalize(kb.title) in excl:
            continue
        if kb.cook_minutes is not None:
            if not 1 <= kb.cook_minutes <= limit:
                continue
            if owned and any(GEAR.get(s, s) not in owned for s in kb.equipment_used):
                continue
        by_key = dict(_required(kb))
        core = list(by_key.values())
        if not core:
            continue
        matched = [c for k, c in by_key.items() if k and k in user_ings]
        if not matched or not _is_safe(kb, blocked):
            continue
        missing = [c for c in core if c not in matched]

        overlap = len(matched) / len(core)
        taste_bonus = min(
            0.35,
            0.14 * sum(1 for f in kb.flavors if f in pref_flavors)
            + 0.10 * sum(1 for m in kb.methods if m in pref_methods)
            + (0.08 if any(_ing_match(p, c) for p in pref_ings for c in core) else 0.0),
        )

        mode_bonus = 0.0
        if combo_mode == "两菜一汤" and kb.category in {"荤菜", "素菜", "汤粥"}:
            mode_bonus = 0.18
        elif combo_mode == "一荤一素" and kb.category in {"荤菜", "素菜", "水产"}:
            mode_bonus = 0.15
        elif combo_mode == "一人快手" and (kb.difficulty == "简单" or kb.category in {"主食", "早餐"}):
            mode_bonus = 0.18
        elif combo_mode == "减脂轻食" and ("清淡" in kb.flavors or "凉拌" in kb.methods or "蒸煮" in kb.methods):
            mode_bonus = 0.22
        # Share the scoring policy with RecipeRagEngine. Pantry coverage contributes at most 0.10.
        reference = 0.0
        if kb.steps_brief.strip():
            reference = 0.55 if kb.source_type in {"original", "adapted"} else 0.25
        named = any(key and key in user_ings and key in kb.title for key in by_key)
        score = reference + (0.15 if named else 0.0) + mode_bonus + taste_bonus + 0.10 * overlap

        hits.append(RagHit(kb, score, matched, missing))

    hits.sort(key=lambda h: (
        -h.score,
        h.recipe.cook_minutes if h.recipe.cook_minutes is not None else float("inf"),
    ))
    if combo_mode == "两菜一汤" and len(hits) > top_k:
        soups = [h for h in hits if h.recipe.category == "汤粥"][:2]
        others = [h for h in hits if h not in soups][:max(1, top_k - len(soups))]
        return (others + soups)[:top_k]
    return hits[:top_k]


COOKING_ACTIONS = [(re.compile(name), re.compile(action)) for name, action in RULES["cookingActions"].items()]


def custom_recipe_rank(recipe: Recipe, hits: list[RagHit]) -> int:
    """Prefer supported traditional preparations. Inventory changes do not change a dish's identity."""
    title = RULES["titleAliases"].get(recipe.title.strip(), recipe.title.strip())
    instructions = " ".join(step.instruction for step in recipe.steps)
    if any(name.search(title) and not action.search(instructions) for name, action in COOKING_ACTIONS):
        return -1
    listed = {_clean_ing_key(x) for x in recipe.matched_ingredients + recipe.missing_ingredients}
    return int(any(
        h.recipe.title == title and h.recipe.source_type in {"original", "adapted"}
        and h.recipe.steps_brief.strip()
        and all(_clean_ing_key(x) in listed for x in h.matched_ingredients + h.missing_core_ingredients)
        for h in hits
    ))


def model_source(recipe: Recipe, hits: list[RagHit]) -> str:
    title = RULES["titleAliases"].get(recipe.title.strip(), recipe.title.strip())
    names = {_clean_ing_key(s) for s in recipe.matched_ingredients + recipe.missing_ingredients}
    matches = [
        h.recipe for h in hits if h.recipe.title == title and
        all(_clean_ing_key(x) in names for x in h.matched_ingredients + h.missing_core_ingredients)
    ]
    if len(matches) != 1:
        return "AI 生成"
    return f"AI 生成 · 同菜参考 {matches[0].source_name} #{matches[0].id}"


def format_hits_for_recommend(hits: list[RagHit]) -> str:
    if not hits:
        return ""
    lines = ["【灵厨食谱库参考 · 家庭配方时间为估计】"]
    lines.append("请核对同菜的常用配料、做法与火候，缺料如实列出，遵守过敏与忌口限制。")
    for idx, h in enumerate(hits, start=1):
        r = h.recipe
        optional = f"可选：{'、'.join(r.optional_ingredients)}。" if r.optional_ingredients else ""
        miss = f"还缺 {'、'.join(h.missing_core_ingredients)}" if h.missing_core_ingredients else "主料已齐"
        qty = f" 配比参考:{r.quantities}。" if r.quantities else ""
        lines.append(
            f"{idx}.《{r.title}》[{r.source_name}][{r.category}/{'/'.join(r.flavors)}/{'/'.join(r.methods)}] "
            f"已有:{'、'.join(h.matched_ingredients)}；{miss}。{optional}{qty} 步骤参考:{r.steps_brief}"
        )
    return "\n".join(lines)


def retrieve_for_chef_ask(
    question: str,
    recipe_title: str | None = None,
    profile: UserProfile | None = None,
    top_k: int = 3,
) -> list[KbRecipe]:
    kb_list = load_kb()
    if not kb_list or top_k <= 0:
        return []
    query = f"{recipe_title or ''} {question}".strip().lower()
    if not query:
        return []
    blocked = _matcher([*(profile.allergens if profile else []), *(profile.excluded_foods if profile else [])])
    scored: list[tuple[KbRecipe, float]] = []
    for kb in kb_list:
        if not kb.title.strip():
            continue
        if not _is_safe(kb, blocked):
            continue
        score = 0.0
        tl = kb.title.lower()
        if recipe_title and (tl in recipe_title.lower() or recipe_title.lower() in tl):
            score += 10.0
        if tl in query:
            score += 8.0
        for ing in kb.ingredients:
            if len(ing) >= 2 and ing.lower() in query:
                score += 2.2
        for fl in kb.flavors:
            if fl.lower() in query:
                score += 1.0
        for md in kb.methods:
            if md.lower() in query:
                score += 1.0
        if score > 0:
            scored.append((kb, score))
    scored.sort(key=lambda x: x[1], reverse=True)
    return [r for r, _ in scored[:top_k]]


FLAVOR_RULES: tuple[tuple[str, tuple[str, ...]], ...] = (
    ("麻辣", ("麻辣", "花椒", "麻椒", "水煮", "口水", "毛血旺")),
    ("香辣", ("干辣椒", "小米辣", "辣子", "辣椒", "剁椒", "虎皮", "辣", "川", "湘")),
    ("酸辣", ("酸辣", "泡椒", "酸菜", "酸汤")),
    ("酸甜", ("糖醋", "番茄", "西红柿", "菠萝", "咕噜", "茄汁", "醋溜", "酸甜")),
    ("蒜香", ("蒜蓉", "蒜香", "蒜泥", "蒜")),
    ("酱香", ("红烧", "豆瓣酱", "酱爆", "京酱", "焖", "卤", "照烧", "黑椒", "酱")),
    ("奶香", ("黄油", "奶油", "芝士", "奶酪", "牛奶", "椰浆")),
    ("五香", ("五香", "十三香", "八角", "桂皮", "卤")),
    ("清淡", ("清炒", "清蒸", "白灼", "凉拌", "清汤", "蒸蛋", "白粥", "清炖")),
    ("咸鲜", ("葱油", "蚝油", "鲜", "家常", "炒蛋", "蒸", "汤")),
)

METHOD_RULES: tuple[tuple[str, tuple[str, ...]], ...] = (
    ("快炒", ("炒", "爆", "煸", "炝")),
    ("焖炖", ("炖", "焖", "红烧", "煲", "卤", "熬", "烧")),
    ("蒸煮", ("蒸", "白灼", "焯", "烫", "水煮", "煮")),
    ("煎烙", ("煎", "烙", "贴", "扒")),
    ("凉拌", ("凉拌", "拌", "拍黄瓜", "口水")),
    ("煲汤", ("汤", "羹", "粥")),
    ("烘烤", ("烤", "空气炸锅", "焗")),
    ("油炸", ("炸", "酥")),
)


def infer_flavors(text: str) -> list[str]:
    matched = [name for name, keys in FLAVOR_RULES if any(k in text for k in keys)][:3]
    return matched or ["咸鲜"]


def infer_methods(text: str) -> list[str]:
    matched = [name for name, keys in METHOD_RULES if any(k in text for k in keys)][:2]
    return matched or ["快炒"]


def describe_preference_match(recipe: Recipe, taste_preferences: list[str] | None) -> str:
    """与安卓端 TasteProfileAnalyzer.describePreferenceMatch 对齐：计算命中的偏爱口味与做法。"""
    if not taste_preferences:
        return ""
    pref_flavors: list[str] = []
    pref_methods: list[str] = []
    for raw in taste_preferences:
        token = raw.strip()
        if not token:
            continue
        if token.startswith("口味:"):
            val = token[3:].strip()
            if val and val not in pref_flavors:
                pref_flavors.append(val)
        elif token.startswith("做法:"):
            val = token[3:].strip()
            if val and val not in pref_methods:
                pref_methods.append(val)
        elif not token.startswith("食材:"):
            if token not in pref_flavors:
                pref_flavors.append(token)
    pref_flavors = pref_flavors[:3]
    pref_methods = pref_methods[:2]
    if not pref_flavors and not pref_methods:
        return ""

    corpus = f"{recipe.title} {recipe.summary} {' '.join(s.title for s in recipe.steps)}"
    inferred_flavors = set(infer_flavors(corpus))
    inferred_methods = set(infer_methods(corpus))
    hit_flavors = [f for f in pref_flavors if f in inferred_flavors][:2]
    hit_methods = [m for m in pref_methods if m in inferred_methods][:1]
    hits = list(dict.fromkeys([*hit_flavors, *hit_methods]))
    if not hits:
        return ""
    return f"贴合偏爱 · {' / '.join(hits)}"


def format_hits_for_chef(hits: list[KbRecipe]) -> str:
    if not hits:
        return ""
    lines = ["【灵厨食谱库参考】"]
    for idx, r in enumerate(hits, start=1):
        opt = f" 可选：{'、'.join(r.optional_ingredients)}" if r.optional_ingredients else ""
        qty = f" 配比:{r.quantities}。" if r.quantities else ""
        lines.append(f"{idx}.《{r.title}》[{r.source_name}]{opt}{qty} 做法:{r.steps_brief}")
    return "\n".join(lines)
