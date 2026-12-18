import json
from pathlib import Path
import re
import unicodedata
from collections.abc import Iterable

from app.models import Ingredient, Recipe, UserProfile

RULES = json.loads((Path(__file__).resolve().parents[2] / "contracts/food/lingchu-rules.json").read_text(encoding="utf-8"))
GROUPS = [(group["terms"], group["members"]) for group in RULES["groups"]]
DEFAULT_PANTRY_STAPLES = frozenset(RULES["staples"])
BENIGN_CULINARY_IDIOMS = ("鱼香", "魚香")


def is_default_pantry_staple(raw: str) -> bool:
    key = _clean_ing_key(raw)
    return bool(key) and key in DEFAULT_PANTRY_STAPLES


def normalize(text: str) -> str:
    text = unicodedata.normalize("NFKC", text).casefold()
    return " ".join(re.findall(r"[^\W_]+", text, re.UNICODE))


def _strip_benign_idioms(text: str) -> str:
    for idiom in BENIGN_CULINARY_IDIOMS:
        text = text.replace(idiom, "")
    return text


def _aliases(terms: Iterable[str]) -> set[str]:
    result: set[str] = set()
    for text in terms:
        term = normalize(text)
        if not term:
            continue
        result.add(term)
        for group, members in GROUPS:
            norm_group = {normalize(g) for g in group}
            if term in norm_group:
                result.update(norm_group)
                for member in members:
                    result.update(normalize(m) for m in member)
            else:
                for member in members:
                    norm_member = {normalize(m) for m in member}
                    if term in norm_member:
                        result.update(norm_member)
                        if group[0] == "花生":
                            result.update(norm_group)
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
    name = unicodedata.normalize("NFKC", raw).strip().casefold()
    name = re.sub(r"^\d+(?:\.\d+)?\s*(?:克|千克|kg|g|ml|毫升|个|斤|根|片|颗|只|块|把|勺|瓣)\s*", "", name)
    name = re.sub(r"\s*(?:[(:，,]|\d|[半一二三四五六七八九十两]+(?:颗|棵|个|粒|把|根|片|斤|克|勺|只|块|瓣|条|碗|杯|袋)|适量|少许|若干).*", "", name).strip()
    return RULES["aliases"].get(name, name)


def reconcile_ingredients(recipe: Recipe, available: set[str] | None) -> tuple[list[str], list[str], int]:
    """同一份按食材主名去重的结果用于卡片、购物单和评分，保留显示用量。"""
    have, need = {}, {}
    for claimed, items in ((True, recipe.matched_ingredients), (False, recipe.missing_ingredients)):
        for raw in items:
            key = _clean_ing_key(raw)
            if not key or key in have or key in need:
                continue
            present = key in DEFAULT_PANTRY_STAPLES or (claimed if available is None else key in available)
            (have if present else need)[key] = raw.strip()
    total = len(have) + len(need)
    score = (200 * len(have) + total) // (2 * total) if total else 0
    return list(have.values()), list(need.values()), score


def filter_recipes(
    recipes: Iterable[Recipe],
    profile: UserProfile,
    available_ingredients: Iterable[Ingredient] | None = None,
    *,
    exclude_titles: Iterable[str] = (),
    unlock_mode: bool = False,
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
            *recipe.matched_ingredients,
            *recipe.missing_ingredients,
        ]
        for sub in recipe.substitutions:
            # 若原菜缺少的配料本身就是过敏原/忌口，整道菜也不可视为安全
            fields.append(sub.missing)
        for step in recipe.steps:
            fields.extend((step.title, step.instruction, step.tip, step.heat))
        if any(map(blocked, fields)):
            continue
        substitutions = [
            item
            for item in recipe.substitutions
            if not (blocked(item.substitute) or blocked(item.note) or is_default_pantry_staple(item.missing))
        ]
        merged_matched, filtered_missing, score = reconcile_ingredients(recipe, available)
        if unlock_mode and (len(filtered_missing) not in (1, 2) or not any(
            not is_default_pantry_staple(x) for x in merged_matched
        )):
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
    return sorted(safe, key=lambda r: r.match_percent, reverse=True)[:3]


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
