"""Search is independent of basket recommendations. Only verified same-dish references supply attribution."""
import json
from pathlib import Path
import re

from app.models import DishIdea, DishSearchRequest, Recipe
from app.rag import (
    RagHit, _is_safe, _required, describe_preference_match, format_hits_for_chef,
    load_kb, model_source,
)
from app.safety import RULES, _clean_ing_key, _matcher, filter_recipes, normalize

SEARCH_RULES = json.loads((Path(__file__).resolve().parents[2] / "contracts/food/dish-search.json")
                          .read_text(encoding="utf-8"))
EXCLUDE = re.compile(SEARCH_RULES["excludePattern"])
EVIDENCE = SEARCH_RULES["evidence"]
TERMS = sorted([*EVIDENCE, *SEARCH_RULES["methods"]], key=len, reverse=True)


def _key(raw: str) -> str:
    title = normalize(raw).replace(" ", "")
    title = RULES["titleAliases"].get(title, title)
    for old, new in SEARCH_RULES["aliases"].items():
        title = title.replace(old, new)
    return title


def _parts(raw: str) -> tuple[str, str]:
    query = _key(re.sub(r"^(?:我?想吃|想做|来一[道份]|帮我找|搜一下)", "", raw))
    style = next((it for it in TERMS if query.startswith(it)), "")
    return style, query.replace(style, "", 1) if style else query


def prepare(body: DishSearchRequest) -> DishSearchRequest:
    extra = [word for x in EXCLUDE.findall(body.query) for word in x.split("、") if word]
    query = EXCLUDE.sub("", body.query).strip("，,。;； ")
    profile = body.profile.model_copy(update={"excluded_foods": list(dict.fromkeys(body.profile.excluded_foods + extra))})
    return body.model_copy(update={"query": query, "profile": profile})


def candidates(search: DishSearchRequest, ideas: list[DishIdea]) -> list[DishIdea]:
    blocked = _matcher(search.profile.allergens + search.profile.excluded_foods)
    style, focus = _parts(search.query)
    if not (style or focus) or blocked(search.query):
        return []
    seen = set()
    accepted = []
    for item in ideas[:5]:
        fields = item.model_dump().values()
        if any(not field.strip() or blocked(field) for field in fields):
            continue
        key = _key(item.title)
        if not key or key in seen or focus not in key + " " + _key(item.main):
            continue
        if focus and style in EVIDENCE and style not in key + item.method:
            continue
        if style in EVIDENCE and style not in key + item.method and not any(
            t in item.method for t in EVIDENCE[style]
        ):
            continue
        seen.add(key)
        accepted.append(item)
    return accepted


def references(search: DishSearchRequest, ideas: list[DishIdea]) -> list[RagHit]:
    blocked = _matcher(search.profile.allergens + search.profile.excluded_foods)
    titles = {RULES["titleAliases"].get(i.title, i.title) for i in ideas}
    result = []
    for kb in load_kb():
        if kb.title not in titles or not _is_safe(kb, blocked):
            continue
        if kb.cook_minutes and kb.cook_minutes > search.profile.max_minutes:
            continue
        required = [name for _, name in _required(kb)]
        if required:
            result.append(RagHit(kb, 0, [], required))
    return result


def generation_prompt(refs: list[RagHit]) -> str:
    return "\n".join((SEARCH_RULES["common"], SEARCH_RULES["generate"], RULES["seasoningPrompt"],
                      RULES["recipeAmountPrompt"], RULES["recipeStepPrompt"], format_hits_for_chef([h.recipe for h in refs])))


def finish(search: DishSearchRequest, ideas: list[DishIdea], rows: list[Recipe], refs: list[RagHit]) -> list[Recipe]:
    requested = {i.title: i for i in ideas}
    style, focus = _parts(search.query)
    valid = []
    for r in rows[:3]:
        item = requested.get(r.title)
        if not item or r.id != item.title or not r.steps or not r.summary.strip():
            continue
        if any(not s.title.strip() or not s.instruction.strip() or not s.heat.strip() for s in r.steps):
            continue
        names = [_key(_clean_ing_key(x)) for x in r.matched_ingredients + r.missing_ingredients]
        if not any(_key(_clean_ing_key(item.main)) in n for n in names):
            continue
        evidence = " ".join(r.matched_ingredients + r.missing_ingredients + [s.instruction for s in r.steps])
        if style in EVIDENCE and not any(t in evidence for t in EVIDENCE[style]):
            continue
        if style in ("麻辣", "酸辣") and not any(t in evidence for t in EVIDENCE["香辣"]):
            continue
        if focus and focus not in _key(r.title) and not any(focus in n for n in names):
            continue
        valid.append(r.model_copy(update={"rag_source": "", "preference_match": ""}))
    safe = filter_recipes(valid, search.profile, search.ingredients, require_match=False)
    return [r.model_copy(update={"rag_source": model_source(r, refs),
                                 "preference_match": describe_preference_match(r, search.taste_preferences)})
            for r in safe]
