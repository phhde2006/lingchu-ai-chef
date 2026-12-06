"""从 Anduin2017/HowToCook (Unlicense) 解析构建灵厨双端共享结构化食谱知识库 recipes_kb.json。"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

CATEGORY_MAP = {
    "aquatic": "水产",
    "breakfast": "早餐",
    "condiment": "酱料",
    "dessert": "甜品",
    "drink": "饮品",
    "meat_dish": "荤菜",
    "semi-finished": "半成品",
    "soup": "汤粥",
    "staple": "主食",
    "vegetable_dish": "素菜",
}

# 与客户端 SafetyFilter / 后端 safety.py 对齐的厨房默认常备油盐干香料
DEFAULT_STAPLES = {
    "油", "食用油", "植物油", "菜籽油", "玉米油", "葵花籽油", "调和油", "色拉油", "大豆油", "橄榄油", "猪油", "香油", "芝麻油", "麻油",
    "盐", "食盐", "细盐", "海盐",
    "糖", "白糖", "白砂糖", "冰糖", "红糖", "绵白糖",
    "生抽", "老抽", "酱油", "味极鲜", "蒸鱼豉油",
    "醋", "米醋", "陈醋", "白醋", "香醋", "镇江香醋",
    "料酒", "黄酒", "花雕酒",
    "鸡精", "味精", "蚝油", "耗油", "鸡粉",
    "淀粉", "玉米淀粉", "生粉", "红薯淀粉", "土豆淀粉", "水淀粉", "芡粉",
    "干辣椒", "辣椒干", "辣椒粉", "辣椒面", "干红辣椒", "红干椒", "辣椒段", "辣椒油",
    "花椒", "花椒粒", "花椒粉", "麻椒", "青花椒",
    "八角", "大料", "桂皮", "香叶", "小茴香", "草果", "丁香", "白芷",
    "孜然", "孜然粉", "孜然粒", "五香粉", "十三香",
    "胡椒粉", "白胡椒粉", "黑胡椒粉", "黑胡椒", "白胡椒",
    "豆瓣酱", "郫县豆瓣酱", "黄豆酱", "甜面酱", "辣酱", "番茄酱", "番茄沙司",
    "水", "清水", "温水", "开水", "热水", "凉白开", "冷水", "纯净水",
}

# 剔除「必备原料和工具」中混入的纯厨具词
TOOL_WORDS = (
    "锅", "铲", "勺", "碗", "盘", "刀", "砧板", "菜板", "筷", "烤箱", "微波炉",
    "空气炸锅", "电磁炉", "燃气灶", "电饭煲", "电饭锅", "高压锅", "蒸笼", "打蛋器",
    "保鲜膜", "锡纸", "油纸", "厨房纸", "漏勺", "滤网", "盆", "搅拌机", "破壁机",
    "料理机", "擀面杖", "模具", "温度计", "电子秤", "量杯", "夹子", "刷子", "削皮器",
)

FLAVOR_RULES: list[tuple[str, tuple[str, ...]]] = [
    ("麻辣", ("麻辣", "花椒", "麻椒", "水煮", "口水鸡", "毛血旺", "火锅")),
    ("香辣", ("干辣椒", "小米辣", "辣子", "辣椒", "剁椒", "虎皮", "川", "湘", "爆炒")),
    ("酸辣", ("酸辣", "泡椒", "酸菜", "酸汤")),
    ("酸甜", ("糖醋", "番茄", "西红柿", "菠萝", "咕噜", "茄汁", "醋溜", "酸甜")),
    ("蒜香", ("蒜蓉", "蒜香", "蒜泥", "金银蒜")),
    ("酱香", ("红烧", "豆瓣酱", "黄豆酱", "甜面酱", "京酱", "酱爆", "焖", "卤", "照烧", "黑椒")),
    ("奶香", ("黄油", "奶油", "芝士", "奶酪", "牛奶", "炼乳", "椰浆")),
    ("五香", ("五香", "十三香", "八角", "桂皮", "香叶", "卤")),
    ("清淡", ("清炒", "清蒸", "白灼", "凉拌", "清汤", "蒸蛋", "白粥", "清炖", "上汤")),
    ("咸鲜", ("葱油", "蚝油", "鲜", "家常", "炒蛋", "蒸", "汤")),
]

METHOD_RULES: list[tuple[str, tuple[str, ...]]] = [
    ("快炒", ("炒", "爆", "煸", "滑炒", "炝")),
    ("焖炖", ("炖", "焖", "红烧", "煲", "卤", "熬", "煮")),
    ("蒸煮", ("蒸", "白灼", "焯", "烫", "水煮")),
    ("煎烙", ("煎", "烙", "贴", "扒")),
    ("凉拌", ("凉拌", "拌", "拍黄瓜", "口水", "蘸")),
    ("煲汤", ("汤", "羹", "粥")),
    ("烘烤", ("烤", "空气炸锅", "烘焙", "焗")),
    ("油炸", ("炸", "酥", "天妇罗")),
]


def clean_md(text: str) -> str:
    text = re.sub(r"!\[[^\]]*\]\([^)]*\)", "", text)
    text = re.sub(r"\[([^\]]+)\]\([^)]*\)", r"\1", text)
    text = re.sub(r"[*_`~>#]", "", text)
    text = re.sub(r"\s+", " ", text)
    return text.strip()


def normalize_ingredient_name(raw: str) -> str:
    s = clean_md(raw)
    # 去掉括号说明、冒号后数量、数字单位等
    s = re.split(r"[（(：:，,、/]", s)[0].strip()
    s = re.sub(r"^[0-9０-９一二三四五六七八九十两半\.\-~～]+\s*(克|g|kg|斤|两|毫升|ml|升|L|勺|汤匙|茶匙|个|颗|根|片|块|把|朵|瓣|段|只|条|碗|杯|滴|盒|袋|包|支)?\s*", "", s, flags=re.IGNORECASE)
    s = re.sub(r"\s*[0-9０-９\.]+.*$", "", s)
    s = re.sub(r"(适量|少许|若干|可选|即可|左右|约)$", "", s).strip()
    return s.strip(" -·•*+=")


def is_tool_item(name: str) -> bool:
    if not name or len(name) > 16:
        return True
    return any(w in name for w in TOOL_WORDS)


def infer_tags(text: str, rules: list[tuple[str, tuple[str, ...]]], fallback: list[str], limit: int = 3) -> list[str]:
    found: list[str] = []
    for tag, keywords in rules:
        if any(k in text for k in keywords):
            found.append(tag)
            if len(found) >= limit:
                break
    return found or fallback


def parse_markdown_recipe(md_path: Path, category_key: str, idx: int) -> dict | None:
    try:
        raw = md_path.read_text(encoding="utf-8")
    except Exception:
        return None

    lines = raw.splitlines()
    title = ""
    for line in lines:
        if line.startswith("# "):
            title = clean_md(line[2:])
            title = re.sub(r"的做法$", "", title).strip()
            break
    if not title or "示例" in title or "模板" in title:
        return None

    # 难度
    diff_match = re.search(r"预估烹饪难度[：:]\s*(★+)", raw)
    stars = len(diff_match.group(1)) if diff_match else 2
    difficulty = "简单" if stars <= 2 else ("中等" if stars <= 4 else "进阶")

    # 按二级标题切分
    sections: dict[str, list[str]] = {"_intro": []}
    cur = "_intro"
    for line in lines:
        if line.startswith("## "):
            cur = clean_md(line[3:])
            sections.setdefault(cur, [])
        elif not line.startswith("# "):
            sections.setdefault(cur, []).append(line)

    intro_lines = [
        clean_md(l) for l in sections.get("_intro", [])
        if l.strip() and "预估烹饪难度" not in l and "预估卡路里" not in l and not l.strip().startswith("!")
    ]
    summary = " ".join(intro_lines)[:110].strip()

    # 提取原料
    raw_ings: list[str] = []
    for sec_name, sec_lines in sections.items():
        if "原料" in sec_name or "食材" in sec_name or "材料" in sec_name:
            for l in sec_lines:
                stripped = l.strip()
                if stripped.startswith(("*", "-", "+")):
                    item = normalize_ingredient_name(stripped[1:].strip())
                    if item and not is_tool_item(item):
                        raw_ings.append(item)

    # 提取量化配比
    qty_items: list[str] = []
    for sec_name, sec_lines in sections.items():
        if "计算" in sec_name or "用量" in sec_name:
            for l in sec_lines:
                stripped = l.strip()
                if stripped.startswith(("*", "-", "+")):
                    q = clean_md(stripped[1:].strip())
                    q = re.sub(r"\s*\*\s*份数", "", q)
                    if q:
                        qty_items.append(q)
    quantities = "；".join(qty_items)[:180]

    # 提取操作步骤
    step_items: list[str] = []
    for sec_name, sec_lines in sections.items():
        if "操作" in sec_name or "步骤" in sec_name:
            for l in sec_lines:
                stripped = l.strip()
                if re.match(r"^(\d+[\.、)]|[\*\-\+])\s+", stripped):
                    s = clean_md(re.sub(r"^(\d+[\.、)]|[\*\-\+])\s+", "", stripped))
                    if s:
                        step_items.append(s)
    if not step_items:
        return None

    steps_brief = " ".join(f"{i+1}.{s}" for i, s in enumerate(step_items))[:280]

    # 区分主配食材与默认常备调料
    ingredients: list[str] = []
    staples: list[str] = []
    seen_ing: set[str] = set()
    seen_st: set[str] = set()
    for name in raw_ings:
        low = name.lower()
        if name in DEFAULT_STAPLES or low in DEFAULT_STAPLES:
            if low not in seen_st:
                seen_st.add(low)
                staples.append(name)
        else:
            if low not in seen_ing:
                seen_ing.add(low)
                ingredients.append(name)

    if not ingredients and not staples:
        return None

    corpus = f"{title} {summary} {' '.join(ingredients)} {' '.join(staples)} {steps_brief}"
    flavors = infer_tags(corpus, FLAVOR_RULES, ["咸鲜"], limit=3)
    methods = infer_tags(corpus, METHOD_RULES, ["快炒"], limit=2)

    return {
        "id": f"htc_{idx:03d}",
        "title": title,
        "category": CATEGORY_MAP.get(category_key, "家常菜"),
        "difficulty": difficulty,
        "ingredients": ingredients[:14],
        "staples": staples[:12],
        "flavors": flavors,
        "methods": methods,
        "summary": summary or f"{CATEGORY_MAP.get(category_key, '家常菜')}经典做法",
        "quantities": quantities,
        "steps_brief": steps_brief,
    }


def main() -> None:
    if len(sys.argv) < 2:
        print("Usage: python build_howtocook_kb.py <HowToCook_dir>")
        sys.exit(1)

    src_root = Path(sys.argv[1]) / "dishes"
    recipes: list[dict] = []
    idx = 1
    for cat_dir in sorted(src_root.iterdir()):
        if not cat_dir.is_dir() or cat_dir.name == "template":
            continue
        for md_file in sorted(cat_dir.rglob("*.md")):
            rec = parse_markdown_recipe(md_file, cat_dir.name, idx)
            if rec:
                recipes.append(rec)
                idx += 1

    payload = {
        "source": "Anduin2017/HowToCook",
        "license": "Unlicense",
        "count": len(recipes),
        "recipes": recipes,
    }

    repo_root = Path(__file__).resolve().parent.parent
    targets = [
        repo_root / "android" / "app" / "src" / "main" / "assets" / "recipes_kb.json",
        repo_root / "backend" / "data" / "recipes_kb.json",
    ]
    serialized = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
    for target in targets:
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(serialized, encoding="utf-8")
        print(f"Wrote {target} ({len(recipes)} recipes, {len(serialized.encode('utf-8')) / 1024:.1f} KB)")


if __name__ == "__main__":
    main()
