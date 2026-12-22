"""由已编辑的家庭配方同时生成 Android 离线卡和双端检索库。默认只做一致性核对。"""
import argparse
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "android/app/src/main/assets"
BACKEND = ROOT / "backend/data/recipes_kb.json"
HOME = ASSETS / "home-recipes.json"
SOURCE = ROOT / "scripts/kitchen_cards.json"
BATCH03 = ROOT / "scripts/batch03_cards.json"
RULES = ROOT / "contracts/food/lingchu-rules.json"


def load(path):
    return json.loads(path.read_text("utf-8"))


def check_collected(ref, rid):
    # Hash refers to a line of the supplied JSONL, never to a downloaded website.
    parent = ref["parent_id"]
    stamp = ref["source_version"]
    url = ref["source_url"]
    return (
        re.fullmatch(r"r3_[0-9a-f]{8}", parent) and
        re.fullmatch(parent + r"(?:_[a-z]+)?_home", rid) and
        ref.get("source_id") == "xiachufang" and ref.get("source_type") == "adapted" and
        ref.get("license_status") == "unspecified" and ref.get("trial") == "not_tested" and
        ref.get("source_hash_scope") == "provided_jsonl_record_no_newline" and
        re.fullmatch(r"[0-9a-f]{64}", ref["source_sha256"]) and
        re.fullmatch(r"\d{14}", stamp) and
        re.fullmatch(r"https://www\.xiachufang\.com/recipe/\d+/", url) and
        url == "https://www.xiachufang.com/" + ref["source_path"] and
        ref["archive_url"] == "https://web.archive.org/web/" + stamp + "/" + url
    )


def compose(originals, homes, records, rules):
    known = {x["title"] for x in originals}
    ids = {x["id"] for x in originals}
    titles = {x["title"] for x in homes}
    sources = {x["id"]: x["title"] for x in originals}
    if len(ids) != len(originals) or not all(sources.get(x["id"]) == x["title"] for x in homes):
        raise ValueError("旧库 ID 或离线卡来源不一致，请先核实快照")
    cards, recipes = list(homes), list(originals)
    for row in records:
        card, ref = row["card"], row["reference"]
        rid, title = card["id"], card["title"]
        if rid in ids or title in titles or title in known or not title.strip():
            raise ValueError(f"重复记录 {rid} {title}")
        collected = rid.startswith("r3_")
        if collected:
            if not check_collected(ref, rid):
                raise ValueError(f"采集来源记录不完整 {title}")
            if not set(card["equipment_used"]) <= rules["equipment"].keys():
                raise ValueError(f"未登记的厨具 {title}")
        elif ref["source_type"] == "adapted":
            if not (rid == ref["parent_id"] + "_home" and ref["source_url"].startswith("https://github.com/")
                    and ref["source_version"] in ref["source_url"] and len(ref["source_sha256"]) == 64):
                raise ValueError(f"缺少快照信息 {title}")
        elif ref["source_type"] != "ai_original" or ref["parent_id"] or ref["source_url"] or not rid.startswith("lc_"):
            raise ValueError(f"原创标记错误 {title}")
        ids.add(rid)
        titles.add(title)
        core, staples, seen = [], [], set()
        for raw in card["matched_ingredients"]:
            name, _, amount = raw.partition(" ")
            key = rules["preparations"].get(name, name)
            key = rules["aliases"].get(key, key)
            valid = re.fullmatch(r"[1-9]\d*(?:\.\d+)?[一-鿿]+|0\.[1-9]\d*[一-鿿]+", amount)
            if collected:
                # Do not invent quantities for source ingredients with no numerical amount.
                interval = re.fullmatch(r"([1-9]\d*)-([1-9]\d*)[一-鿿]+", amount)
                valid = valid or amount in ("", "适量", "少许", "若干") or (
                    interval and int(interval[1]) <= int(interval[2]))
                if name not in rules["scanNames"] or name in rules["equipment"] or raw != raw.strip():
                    raise ValueError(f"食材未登记或混入工具 {title} {name}")
            if not key or key in seen or not valid:
                raise ValueError(f"用料异常 {title} {raw}")
            seen.add(key)
            (staples if key in rules["staples"] else core).append(name)
        steps = card["steps"]
        if not core or len(steps) < 3 or not 1 <= card["cook_minutes"] <= 240 or not all(
            x["id"] == i and x["title"] and x["instruction"].endswith("。") and x["heat"]
            for i, x in enumerate(steps, 1)
        ):
            raise ValueError(f"配方不完整 {title}")
        cards.append(card)
        recipes.append({
            **{k: card[k] for k in ("id", "title", "summary", "difficulty", "cook_minutes", "equipment_used")},
            **{k: row[k] for k in ("category", "flavors", "methods")},
            "ingredients": core, "staples": staples, "optional_ingredients": [],
            "quantities": "、".join(card["matched_ingredients"]),
            "steps_brief": "".join(x["instruction"] for x in steps), **ref,
        })
    payload = {"source": "Anduin2017/HowToCook + LingChu Home", "license": "mixed",
               "licenses": {"htc_": "Unlicense", "r2_": "unspecified", "r3_": "unspecified", "lc_": "ai_generated"},
               "count": len(recipes), "recipes": recipes}
    return payload, cards


def rebuild(*, write=False, originals=None):
    raw = load(BACKEND)["recipes"]
    home = load(HOME)
    if any(not x["id"].startswith(("htc_", "r2_", "r3_", "lc_")) for x in raw + home):
        raise ValueError("有其他来源的记录，暂不覆盖")
    if originals is None:
        originals = [x for x in raw if x["id"].startswith("htc_")]
    records = load(SOURCE) + load(BATCH03)
    old = [x for x in home if x["id"].startswith("htc_")]
    payload, cards = compose(originals, old, records, load(RULES))
    if (not {x["id"] for x in raw} <= {x["id"] for x in payload["recipes"]}
            or not {x["id"] for x in home} <= {x["id"] for x in cards}):
        raise ValueError("构建将丢失已有记录，请先迁移")
    packed = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode()
    pretty = (json.dumps(cards, ensure_ascii=False, indent=2) + "\n").encode()
    for path, data in ((BACKEND, packed), (ASSETS / BACKEND.name, packed), (HOME, pretty)):
        if write:
            temp = path.with_suffix(".kitchen.tmp")
            temp.write_bytes(data)
            temp.replace(path)
        if path.read_bytes() != data:
            raise ValueError(f"{path.name} 与源数据不一致")
    print(f"OK: KB {payload['count']}, offline {len(cards)}, edited {len(records)}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="写入三个仓库文件")
    rebuild(write=parser.parse_args().write)
