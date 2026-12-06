"""灵厨后端轻量食谱 RAG 检索引擎（基于 Anduin2017/HowToCook Unlicense 公开食谱库）。"""

from __future__ import annotations

import json
from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path

from app.models import Ingredient, UserProfile
from app.safety import _matcher, is_default_pantry_staple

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
                )
            )
        return tuple(out)
    except Exception:
        return ()


def _ing_match(a: str, b: str) -> bool:
    al, bl = a.strip().lower(), b.strip().lower()
    if not al or not bl:
        return False
    return al == bl or al in bl or bl in al


def _is_safe(kb: KbRecipe, blocked_fn) -> bool:
    fields = [
        kb.title,
        kb.summary,
        kb.category,
        *kb.flavors,
        *kb.methods,
        *kb.ingredients,
        *kb.staples,
        kb.quantities,
        kb.steps_brief,
    ]
    return not any(blocked_fn(f) for f in fields)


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
    user_ings = [i.name.strip() for i in ingredients if i.name.strip()]
    excl = {t.strip().lower() for t in (exclude_titles or []) if t.strip()}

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

    unlock_mode = combo_mode == "补料解锁"
    hits: list[RagHit] = []
    for kb in kb_list:
        if kb.title.strip().lower() in excl:
            continue
        if not _is_safe(kb, blocked):
            continue
        core = [x for x in kb.ingredients if not is_default_pantry_staple(x)]
        if not core:
            continue
        matched = [c for c in core if any(_ing_match(u, c) for u in user_ings)]
        if not matched:
            continue
        missing = [c for c in core if c not in matched]

        overlap = len(matched) / len(core)
        taste_bonus = min(
            0.35,
            0.14 * sum(1 for f in kb.flavors if f in pref_flavors)
            + 0.10 * sum(1 for m in kb.methods if m in pref_methods)
            + (0.08 if any(_ing_match(p, c) for p in pref_ings for c in core) else 0.0),
        )

        if unlock_mode:
            if len(missing) == 1:
                mode_bonus = 0.55
            elif len(missing) == 2:
                mode_bonus = 0.42
            else:
                continue
            score = 0.35 * overlap + 0.12 * min(len(matched), 3) + mode_bonus + taste_bonus
        else:
            mode_bonus = 0.0
            if combo_mode == "两菜一汤" and kb.category in {"荤菜", "素菜", "汤粥"}:
                mode_bonus = 0.18
            elif combo_mode == "一荤一素" and kb.category in {"荤菜", "素菜", "水产"}:
                mode_bonus = 0.15
            elif combo_mode == "减脂轻食" and ("清淡" in kb.flavors or "凉拌" in kb.methods or "蒸煮" in kb.methods):
                mode_bonus = 0.22
            score = 0.55 * overlap + 0.10 * min(len(matched), 4) - 0.06 * len(missing) + mode_bonus + taste_bonus

        hits.append(RagHit(kb, score, matched, missing))

    hits.sort(key=lambda h: h.score, reverse=True)
    return hits[:top_k]


def format_hits_for_recommend(hits: list[RagHit], unlock_mode: bool = False) -> str:
    if not hits:
        return ""
    lines = ["【公开真实食谱库（HowToCook）RAG 参考知识】"]
    if unlock_mode:
        lines.append("以下真实食谱与用户现有食材有交集且仅需补买 1~2 样主配菜即可解锁，请优先参考其精准配比与真实步骤耗时：")
    else:
        lines.append("以下为本地食谱库召回的高相关真实菜谱，请优先参考其精准用量、火候与真实耗时：")
    for idx, h in enumerate(hits, start=1):
        r = h.recipe
        miss = f"需补买:{'、'.join(h.missing_core_ingredients)}" if h.missing_core_ingredients else "主料已齐"
        qty = f" 配比参考:{r.quantities}。" if r.quantities else ""
        lines.append(
            f"{idx}.《{r.title}》[{r.category}/{'/'.join(r.flavors)}/{'/'.join(r.methods)}] "
            f"已有:{'、'.join(h.matched_ingredients)}；{miss}。{qty} 步骤参考:{r.steps_brief}"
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
        if score > 0:
            scored.append((kb, score))
    scored.sort(key=lambda x: x[1], reverse=True)
    return [r for r, _ in scored[:top_k]]


def format_hits_for_chef(hits: list[KbRecipe]) -> str:
    if not hits:
        return ""
    lines = ["【公开食谱库（HowToCook）参考资料】"]
    for idx, r in enumerate(hits, start=1):
        qty = f" 配比:{r.quantities}。" if r.quantities else ""
        lines.append(f"{idx}.《{r.title}》{qty} 做法:{r.steps_brief}")
    return "\n".join(lines)
