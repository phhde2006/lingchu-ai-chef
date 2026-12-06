import re
import unicodedata
from collections.abc import Iterable

from app.models import Ingredient, Recipe, UserProfile

# 顶层组标签会展开所有成员；甲壳/贝类（shellfish）也会覆盖虾蟹贝蚝
GROUPS = (
    (
        ("花生", "落花生", "peanut", "peanuts", "groundnut", "groundnuts", "arachis"),
        (
            ("花生油", "花生酱", "花生粉", "花生米", "peanut oil", "peanut butter", "groundnut oil", "arachis oil"),
        ),
    ),
    (
        ("海鲜", "海產", "海产", "水产", "seafood"),
        (
            ("鱼", "魚", "鱼露", "魚露", "鱼丸", "fish", "fish sauce", "anchovy", "anchovies", "salmon", "tuna", "cod", "鳕", "鲑", "三文鱼", "金枪鱼", "鲈鱼", "带鱼"),
            ("甲壳类", "贝类", "贝", "貝", "shellfish", "crustacean", "mollusk", "mollusc", "蛤", "花甲", "clam", "clams", "mussel", "mussels", "虾", "蝦", "虾仁", "虾皮", "虾酱", "shrimp", "shrimps", "prawn", "prawns", "lobster", "lobsters", "蟹", "蟹肉", "crab", "crabs", "牡蛎", "生蚝", "蚝油", "蠔油", "oyster", "oysters", "oyster sauce", "扇贝", "干贝", "瑶柱", "scallop", "scallops", "鱿鱼", "乌贼", "墨鱼", "章鱼", "squid", "calamari", "octopus", "鲍鱼", "abalone"),
        ),
    ),
    (
        ("奶制品", "乳制品", "乳製品", "乳品", "牛奶", "牛乳", "乳蛋白", "dairy", "milk", "cow's milk"),
        (
            ("奶酪", "芝士", "起司", "cheese", "parmesan", "mozzarella", "cheddar"),
            ("奶油", "鮮奶油", "淡奶油", "cream"),
            ("黄油", "牛油", "黃油", "butter", "ghee"),
            ("酸奶", "优格", "yogurt", "yoghurt"),
            ("乳清", "whey"),
            ("酪蛋白", "casein", "caseinate"),
            ("奶粉", "炼乳", "乳糖", "奶精", "milk powder", "condensed milk", "lactose"),
        ),
    ),
    (
        ("麸质", "麩質", "麵筋", "面筋", "gluten", "小麦", "小麥", "wheat"),
        (
            ("面粉", "麵粉", "flour", "semolina"),
            ("面条", "麵條", "挂面", "乌冬", "意面", "noodle", "noodles", "pasta", "udon"),
            ("面包", "麵包", "面包糠", "bread", "breadcrumbs", "bread crumbs", "seitan"),
            ("大麦", "黑麦", "barley", "rye", "malt", "麦芽"),
        ),
    ),
    (
        ("鸡蛋", "雞蛋", "egg", "eggs"),
        (("蛋黄", "蛋白", "蛋清", "egg yolk", "egg white", "mayonnaise", "蛋黄酱", "沙拉酱"),),
    ),
    (
        ("大豆", "黄豆", "soy", "soya", "soybean", "soybeans"),
        (("豆腐", "豆浆", "豆皮", "腐竹", "酱油", "生抽", "老抽", "豆瓣酱", "tofu", "soy sauce", "miso", "tempeh"),),
    ),
    (
        ("芝麻", "sesame"),
        (("芝麻油", "麻油", "香油", "芝麻酱", "tahini", "sesame oil"),),
    ),
    (
        ("坚果", "樹堅果", "tree nut", "tree nuts", "nuts"),
        (
            ("核桃", "walnut", "walnuts"),
            ("杏仁", "巴旦木", "almond", "almonds"),
            ("腰果", "cashew", "cashews"),
            ("榛子", "hazelnut", "hazelnuts"),
            ("开心果", "pistachio", "pistachios"),
            ("碧根果", "山核桃", "pecan", "pecans"),
        ),
    ),
    (("香菜", "芫荽", "芫茜", "胡荽", "cilantro", "coriander", "chinese parsley"), ()),
)

# 不含真鱼肉的汉语固定调味词（避免单字「鱼」误杀不含鱼类的素菜如鱼香茄子）
BENIGN_CULINARY_IDIOMS = ("鱼香", "魚香")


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
    patterns: list[str] = []
    for term in sorted(_aliases(terms), key=len, reverse=True):
        if any("\u3400" <= char <= "\u9fff" for char in term):
            patterns.append(re.escape(term.replace(" ", "")))
        else:
            phrase = r"\s+".join(map(re.escape, term.split()))
            patterns.append(rf"(?<![a-z0-9]){phrase}(?![a-z0-9])")
    pattern = re.compile("|".join(patterns)) if patterns else None

    def contains(text: str) -> bool:
        if pattern is None or not text:
            return False
        scrubbed = _strip_benign_idioms(text)
        clean = normalize(scrubbed)
        clean = re.sub(r"(?<=[\u3400-\u9fff]) (?=[\u3400-\u9fff])", "", clean)
        return bool(pattern.search(clean))

    return contains


def contains_allergen_term(text: str, allergens: Iterable[str]) -> bool:
    checker = _matcher(allergens)
    return checker(text)


def _clean_ing_key(raw: str) -> str:
    # 提取食材主名用于去重计分（如 "鸡蛋 3个" -> "鸡蛋"）
    first = raw.strip().split()[0] if raw.strip() else ""
    first = re.sub(r"[0-9０-９]+.*$", "", first).strip()
    return normalize(first or raw)


def _compute_match_percent(
    matched_list: list[str],
    missing_list: list[str],
    available_ingredients: Iterable[Ingredient] | None = None,
) -> int:
    matched_keys = {k for k in (_clean_ing_key(x) for x in matched_list) if k}
    missing_keys = {k for k in (_clean_ing_key(x) for x in missing_list) if k} - matched_keys
    if available_ingredients is not None:
        avail_keys = {_clean_ing_key(i.name) for i in available_ingredients if _clean_ing_key(i.name)}
        if avail_keys:
            verified_matched = {
                mk for mk in matched_keys if any(mk in ak or ak in mk for ak in avail_keys)
            }
            unverified = matched_keys - verified_matched
            matched_keys = verified_matched
            missing_keys |= unverified
    total = len(matched_keys) + len(missing_keys)
    if total == 0:
        return 0
    return round(100 * len(matched_keys) / total)


def filter_recipes(
    recipes: Iterable[Recipe],
    profile: UserProfile,
    available_ingredients: Iterable[Ingredient] | None = None,
) -> list[Recipe]:
    blocked = _matcher([*profile.allergens, *profile.excluded_foods])
    safe: list[Recipe] = []
    for recipe in recipes:
        if not recipe.steps:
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
            fields.extend((step.title, step.instruction, step.tip))
        if any(map(blocked, fields)):
            continue
        substitutions = [
            item
            for item in recipe.substitutions
            if not (blocked(item.substitute) or blocked(item.note))
        ]
        score = _compute_match_percent(
            recipe.matched_ingredients,
            recipe.missing_ingredients,
            available_ingredients,
        )
        safe.append(
            recipe.model_copy(
                update={
                    "substitutions": substitutions,
                    "match_percent": score,
                }
            )
        )
    return sorted(safe, key=lambda r: r.match_percent, reverse=True)[:3]
