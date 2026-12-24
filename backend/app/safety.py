import json
from pathlib import Path
import re
import unicodedata
from collections.abc import Callable, Iterable

from app.models import Ingredient, Recipe, RecognizedIngredient, UserProfile

RULES = json.loads((Path(__file__).resolve().parents[2] / "contracts/food/lingchu-rules.json").read_text(encoding="utf-8"))
GROUPS = [(group["terms"], group["members"]) for group in RULES["groups"]]
DEFAULT_PANTRY_STAPLES = frozenset(RULES["staples"] + RULES["seasonings"])
BENIGN_CULINARY_IDIOMS = ("鱼香", "魚香")


def _is_staple_key(key: str, title: str) -> bool:
    """Keep ingredient identity intact for restrictions and ingredient-specific recipes."""
    return (
        key in DEFAULT_PANTRY_STAPLES or key in RULES["dishSeasonings"].get(title, ())
    ) and RULES["seasoningMains"].get(title) != key


def is_default_pantry_staple(raw: str, title: str = "") -> bool:
    return _is_staple_key(_clean_ing_key(raw), title.strip())


def normalize(text: str) -> str:
    text = unicodedata.normalize("NFKC", text).casefold()
    return " ".join(re.findall(r"[^\W_]+", text, re.UNICODE))


def _strip_benign_idioms(text: str) -> str:
    for idiom in BENIGN_CULINARY_IDIOMS:
        text = text.replace(idiom, "")
    return text


NAME_PREFIX = re.compile(RULES["namePrefix"])
NAME_SUFFIX = re.compile(RULES["nameSuffix"])
CUT_ANNOTATION = re.compile(RULES["cutAnnotation"])
SCAN_NAMES = frozenset(RULES["scanNames"])
UNCERTAIN = frozenset(RULES["uncertainFoods"])


def bare_name(raw: str) -> str:
    name = unicodedata.normalize("NFKC", raw).strip().casefold()
    name = re.sub(r"(?<=[\u3400-\u9fff]) (?=[\u3400-\u9fff])", "", name)
    if name in SCAN_NAMES:
        return name
    value = NAME_PREFIX.sub("", name).strip()
    for _ in range(2):
        value = NAME_SUFFIX.sub("", value).strip()
    return value or name


def ingredient_identity(name: str) -> str:
    key = bare_name(name)
    return RULES["aliases"].get(key, key)


def clean_recognized(items: list[RecognizedIngredient]) -> list[RecognizedIngredient]:
    """Retain unknown names for confirmation. Never invent both sides of an alternative."""
    seen = {}
    for item in items:
        raw = item.name.strip()
        if not raw:
            continue
        parts = [v.strip() for v in re.split("[、，,；;\\n]+", raw) if v.strip()]
        split = len(parts) > 1 and all(bare_name(v) in SCAN_NAMES for v in parts)
        for name in parts if split else [raw]:
            key = ingredient_identity(name)
            bare = bare_name(name)
            review = item.needs_review or split or bare not in SCAN_NAMES or key in UNCERTAIN or bare in UNCERTAIN
            if key in seen:
                prior = seen[key]
                seen[key] = prior.model_copy(update={"needs_review": prior.needs_review or review})
            else:
                seen[key] = RecognizedIngredient(
                    name=name, category="其他" if split else (item.category.strip() or "其他"), needs_review=review
                )
    return list(seen.values())


SYNONYMS: dict[str, set[str]] = {}
for alias, canonical in RULES["aliases"].items():
    SYNONYMS.setdefault(canonical, set()).add(alias)


def _aliases(terms: Iterable[str]) -> set[str]:
    result: set[str] = set()

    def include(word: str):
        key = ingredient_identity(word)
        result.add(key)
        result.update(SYNONYMS.get(key, ()))

    for raw in terms:
        term = ingredient_identity(normalize(raw))
        if not term:
            continue
        include(term)
        for group, members in GROUPS:
            if term in {ingredient_identity(normalize(g)) for g in group}:
                for word in group:
                    include(word)
                for member in members:
                    for word in member:
                        include(word)
            else:
                for member in members:
                    if term in {ingredient_identity(normalize(m)) for m in member}:
                        for word in member:
                            include(word)
                        if group[0] == "花生":
                            for word in group:
                                include(word)
    return result


def _matcher(terms: Iterable[str]):
    raw_terms = list(terms)
    user_blocks_idiom = any(
        normalize(idiom) in normalize(t)
        for t in raw_terms
        for idiom in BENIGN_CULINARY_IDIOMS
    )
    patterns: list[str] = []
    for term in sorted(_aliases(raw_terms), key=len, reverse=True):
        if any("\u3400" <= char <= "\u9fff" for char in term):
            if term == "葱":
                patterns.append(r"(?<![洋圆])葱")
            elif term in ("鱼", "魚"):
                patterns.append(term + r"(?!腥草)")
            elif term == "贝":
                patterns.append(r"贝(?!贝南瓜)(?!(?<=贝贝)南瓜)")
            elif term in ("牛肝", "羊肚"):
                patterns.append(term + r"(?!菌)")
            else:
                patterns.append(re.escape(term.replace(" ", "")))
        else:
            phrase = r"\s+".join(map(re.escape, term.split()))
            patterns.append(rf"(?<![a-z0-9]){phrase}(?![a-z0-9])")
    pattern = re.compile("|".join(patterns)) if patterns else None

    def contains(text: str) -> bool:
        if pattern is None or not text:
            return False
        scrubbed = text if user_blocks_idiom else _strip_benign_idioms(text)
        clean = normalize(scrubbed)
        clean = re.sub(r"(?<=[\u3400-\u9fff]) (?=[\u3400-\u9fff])", "", clean)
        return bool(pattern.search(clean))

    return contains


def contains_allergen_term(text: str, allergens: Iterable[str]) -> bool:
    checker = _matcher(allergens)
    return checker(text)


def _clean_ing_key(raw: str) -> str:
    name = CUT_ANNOTATION.sub("", bare_name(raw)).strip()
    prepared = RULES["preparations"].get(name, name)
    return RULES["aliases"].get(prepared, prepared)


GEAR = {name: gear for gear, aliases in RULES["equipment"].items() for name in [gear, *aliases]}
PROTEIN = tuple(RULES["proteinFoods"])
SOUP = re.compile(r"汤$|羹$|汤品$|浓汤|清汤|蛋花汤|煲汤")
STEP_FOODS = set(RULES["stepFoods"])
FOOD_WORDS = STEP_FOODS | DEFAULT_PANTRY_STAPLES | {
    word for table in ("aliases", "preparations") for word, key in RULES[table].items() if key in STEP_FOODS
}
FIND_FOOD = re.compile("|".join(re.escape(w) for w in sorted(FOOD_WORDS, key=len, reverse=True) if len(w) >= 2))
ACTION = re.compile(r"(?:加入|下入|倒入|放入|拌入|铺上|加上|撒入|把|将|和|与|、|再加|放|加|下)\s*(?:切好的?|洗净的?|适量|少许|准备好的?)?\s*$")
OPTIONAL = re.compile("可选|可以不|可不|可省|如果|喜欢|也可|可以加|酌情|不加|替代|代替|换成|不用|不要|无需|不放")


def _unlisted(recipe: Recipe):
    listed = {_clean_ing_key(x) for x in recipe.matched_ingredients + recipe.missing_ingredients}
    for step in recipe.steps:
        for clause in re.split("[，,。；;\n]", step.instruction):
            if OPTIONAL.search(clause):
                continue
            for match in FIND_FOOD.finditer(clause):
                key = _clean_ing_key(match.group())
                if key not in STEP_FOODS or not ACTION.search(clause[:match.start()]):
                    continue
                if not listed.intersection(RULES["stepReferences"].get(key, ())):
                    yield match.group()


def _allowed(recipe: Recipe, profile: UserProfile, mode: str | None) -> bool:
    limit = min(15, profile.max_minutes) if mode == "一人快手" else profile.max_minutes
    if not 1 <= recipe.cook_minutes <= limit:
        return False
    if not profile.equipment:
        return True
    owned = {GEAR.get(name.strip().lower(), name.strip()) for name in profile.equipment}
    text = " ".join(recipe.equipment_used + [step.instruction for step in recipe.steps]).lower()
    return not any(word in text and gear not in owned for word, gear in GEAR.items())


def _protein(recipe: Recipe) -> bool:
    return any(
        any(word in _clean_ing_key(raw).replace("鱼腥草", "").replace("贝贝南瓜", "") for word in PROTEIN)
        for raw in recipe.matched_ingredients + recipe.missing_ingredients if not is_default_pantry_staple(raw, recipe.title)
    )


def _roles(recipes: list[Recipe], mode: str | None) -> tuple[list[Recipe], str]:
    mains = [r for r in recipes if not SOUP.search(r.title.strip())]
    missing = []
    if mode == "一荤一素":
        chosen = []
        for protein, label in ((True, "一道主菜"), (False, "一道素菜")):
            dish = next((r for r in mains if _protein(r) == protein), None)
            if dish is None:
                missing.append(label)
            else:
                chosen.append(dish)
    elif mode == "两菜一汤":
        soups = [r for r in recipes if SOUP.search(r.title.strip())]
        chosen = mains[:2] + soups[:1]
        if len(mains) < 2:
            missing.append("一道菜" if mains else "两道菜")
        if not soups:
            missing.append("一道汤")
    else:
        return recipes[:3], ""
    notice = f"{mode}还差{'、'.join(missing)}，可调整食材再试。" if missing else ""
    return chosen, notice


def reconcile_ingredients(recipe: Recipe, available: set[str] | None) -> tuple[list[str], list[str], int]:
    """同一份按食材主名去重的结果用于卡片、购物单和评分，保留显示用量。"""
    have, need = {}, {}
    title = recipe.title.strip()
    for claimed, items in ((True, recipe.matched_ingredients), (False, recipe.missing_ingredients), (False, _unlisted(recipe))):
        for raw in items:
            key = _clean_ing_key(raw)
            if not key or key in have or key in need:
                continue
            present = _is_staple_key(key, title) or (claimed if available is None else key in available)
            (have if present else need)[key] = raw.strip()
    core = sum(not _is_staple_key(k, title) for k in have)
    total = core + len(need)
    score = (200 * core + total) // (2 * total) if total else 0
    return list(have.values()), list(need.values()), score


def filter_recipes(
    recipes: Iterable[Recipe],
    profile: UserProfile,
    available_ingredients: Iterable[Ingredient] | None = None,
    *,
    exclude_titles: Iterable[str] = (),
    combo_mode: str | None = None,
    require_match: bool = True,
    custom_rank: Callable[[Recipe], int] | None = None,
) -> list[Recipe]:
    blocked = _matcher([*profile.allergens, *profile.excluded_foods])
    available = None if available_ingredients is None else {_clean_ing_key(i.name) for i in available_ingredients}
    seen = {normalize(title) for title in exclude_titles}
    safe: list[Recipe] = []
    for recipe in recipes:
        title = normalize(recipe.title)
        if not title or title in seen or not any(step.instruction.strip() for step in recipe.steps):
            continue
        fields = [
            recipe.title,
            recipe.summary,
            recipe.preference_match,
            *recipe.matched_ingredients,
            *recipe.missing_ingredients,
        ]
        for sub in recipe.substitutions:
            # 若原菜缺少的配料本身就是过敏原/忌口，整道菜也不可视为安全
            fields.append(sub.missing)
        for step in recipe.steps:
            fields.extend((step.title, step.instruction, step.tip, step.heat))
        if any(map(blocked, fields)) or not _allowed(recipe, profile, combo_mode):
            continue
        substitutions = [
            item
            for item in recipe.substitutions
            if not (blocked(item.substitute) or blocked(item.note) or is_default_pantry_staple(item.missing, recipe.title))
        ]
        merged_matched, filtered_missing, score = reconcile_ingredients(recipe, available)
        has_core = any(not is_default_pantry_staple(raw, recipe.title) for raw in merged_matched)
        if require_match and available is not None and not has_core:
            continue
        seen.add(title)
        safe.append(
            recipe.model_copy(
                update={
                    "matched_ingredients": merged_matched,
                    "missing_ingredients": filtered_missing,
                    "substitutions": substitutions,
                    "match_percent": score,
                }
            )
        )
    if custom_rank is not None:
        safe.sort(key=custom_rank, reverse=True)
    else:
        safe.sort(key=lambda r: (
            -r.match_percent,
            -sum(not is_default_pantry_staple(raw, r.title) for raw in r.matched_ingredients),
            r.cook_minutes,
        ))
    return _roles(safe, combo_mode)[0]


class AnswerGuard:
    """按完整句子核对限制，分片和换行均不会提前暴露待核对的词。"""

    def __init__(self, profile: UserProfile | None) -> None:
        terms = [*profile.allergens, *profile.excluded_foods] if profile else []
        self.blocked = _matcher(terms) if terms else None
        self.pending: list[str] = []

    def feed(self, text: str, final: bool = False) -> str:
        if self.blocked is None:
            return text
        out = []
        for part in re.split(r"(?<=[。！？!?])", text):
            if not part:
                continue
            self.pending.append(part)
            if part[-1] in "。！？!?":
                out.append(self._flush())
        if final and self.pending:
            out.append(self._flush())
        return "".join(out)

    def _flush(self) -> str:
        sentence = "".join(self.pending)
        self.pending.clear()
        if not self.blocked(sentence):
            return sentence
        if sentence.lstrip().startswith(("避免", "请勿", "不要", "请避免", "不能")):
            return "请避开档案中受限的食材，并核对配料表。"
        return "已隐藏涉及过敏原或忌口的内容，请换用符合档案的食材。"
