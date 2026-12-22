"""Audit the packaged pantry catalog. Only literal names/aliases count toward coverage."""

import argparse
import csv
import json
import unicodedata
from collections import Counter
from pathlib import Path

MAIN = Path(__file__).resolve().parents[1] / "android/app/src/main"
ATLAS = "https://huggingface.co/datasets/ionicam/ingredient-atlas/blob/e09a931655591427bd963ea03876ab82a94db7c9"
COMMONS = {
    "bai-zhi": "Dried_angelica_dahurica_slices.jpg",
    "qinghua": "Green_peppercorns_(1).jpg",
    "sweet-bean-sauce": "Sweetnoodlesauce.jpg",
}
# Only headings and tools. Generic or ambiguous food terms stay in the denominator.
NON_FOODS = {"工具", "原料", "手动压汁器", "注", "杯子", "必备", "筛网", "隔热手套", "辅料", "主料"}


def source_url(photo, origin):
    if origin == "灵厨":
        return "灵厨 · AI 补图"
    if origin == "Commons":
        return "https://commons.wikimedia.org/wiki/File:" + COMMONS[photo]
    return f"{ATLAS}/images/webp/512/{origin}/{photo}.webp"


def load_catalog():
    index, images = {}, set()
    lookup = {}
    rules = Path(__file__).resolve().parents[1] / "contracts/food/lingchu-rules.json"
    scan_names = set(json.loads(rules.read_text(encoding="utf-8"))["scanNames"])
    spelling = {}
    for line in (MAIN / "resources/dish-pinyin.tsv").read_text(encoding="utf-8").splitlines():
        term, full, initials = line.split("\t")
        spelling[term] = [full, initials]
    for line in (MAIN / "resources/pantry.tsv").read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        name, group, image, aliases, phonetics, origin = line.split("\t")
        if spelling.get(name) != phonetics.split()[:2]:
            raise ValueError(f"Search spelling mismatch for {name}. Run scripts/build_search_pinyin.py")
        if image in images:
            raise ValueError(f"Repeated image ID: {image}")
        images.add(image)
        for key in [name, *aliases.split()]:
            # Match the Android lookup, where XO酱 and xo酱 are the same key.
            normalized = unicodedata.normalize("NFKC", key.strip()).lower()
            if normalized in lookup:
                raise ValueError(f"Duplicate name or alias: {key} / {lookup[normalized]}")
            if normalized not in scan_names:
                raise ValueError(f"Name missing from scanNames: {key}")
            lookup[normalized] = key
            index[key] = (name, group, image + ".webp", source_url(image, origin))
    packaged = {file.stem for file in (MAIN / "assets/pantry").glob("*.webp")}
    if packaged != images:
        raise ValueError(f"Catalog and image files differ: {images ^ packaged}")
    print(f"Catalog: {len(images)} images, {len(index)} names including aliases")
    return index


def counts(recipes, fields):
    return Counter(
        name
        for recipe in recipes
        for name in {raw.strip() for field in fields for raw in recipe[field]}
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--csv", type=Path, help="Export recurring names, including excluded headings and tools")
    args = parser.parse_args()
    index = load_catalog()
    recipes = json.loads((MAIN / "assets/recipes_kb.json").read_text(encoding="utf-8"))["recipes"]
    print(f"Recipes: {len(recipes)}")
    ingredients = counts(recipes, ["ingredients"])
    staples = counts(recipes, ["staples"])
    union = counts(recipes, ["ingredients", "staples"])
    passed = True
    for label, all_names in [("ingredients", ingredients), ("staples", staples), ("combined", union)]:
        names = {name: n for name, n in all_names.items() if n >= 2 and name not in NON_FOODS}
        matched = names.keys() & index.keys()
        rate = len(matched) / len(names) if names else 0
        occurrences = sum(names[k] for k in matched)
        print(f"{label}: {len(matched)}/{len(names)} ({rate:.2%}), mentions {occurrences}/{sum(names.values())}")
        print("Missing:", ", ".join(sorted(names.keys() - matched)) or "-")
        passed = passed and rate >= 0.95
    if args.csv:
        with args.csv.open("w", encoding="utf-8-sig", newline="") as file:
            out = csv.writer(file)
            out.writerow(["菜谱原名", "菜谱数", "食材栏", "常备调料栏", "状态", "图库条目", "分类", "素材", "来源"])
            for key, n in sorted(union.items(), key=lambda item: (-item[1], item[0])):
                if n < 2:
                    continue
                status = "有图" if key in index else "无专图 · 保留原名"
                if key in NON_FOODS:
                    status = "未计入 · 工具或栏目"
                out.writerow([key, n, ingredients[key], staples[key], status, *index.get(key, ("",) * 4)])
    if not passed:
        raise SystemExit("Photo coverage below 95%")


if __name__ == "__main__":
    main()
