"""Rebuild the bundled dish/keyword pinyin index after KB changes. Build-time only: pip install pypinyin."""
import json
import re
from pathlib import Path

from pypinyin import lazy_pinyin

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "android/app/src/main"
kb = json.loads((APP / "assets/recipes_kb.json").read_text(encoding="utf-8"))["recipes"]
rules = json.loads((ROOT / "contracts/food/dish-search.json").read_text(encoding="utf-8"))
terms = set(rules["evidence"]) | set(rules["methods"]) | set(rules["aliases"])
terms.update(("香辣虾", "香辣排骨", "香辣鸡爪", "红烧排骨", "红烧肉", "红烧鱼", "番茄炒蛋", "麻辣香锅"))
for row in kb:
    terms.add(row["title"])
    terms.update(row["flavors"] + row["methods"])
pantry_spelling = {}
for row in (APP / "resources/pantry.tsv").read_text(encoding="utf-8").splitlines():
    if row and not row.startswith("#"):
        name, _, _, aliases, phonetics, _ = row.split("\t")
        # Use the same curated primary reading as the picker, including 长茄子 and XO酱.
        pantry_spelling[name] = phonetics.split()[:2]
        terms.add(name)
        terms.update(aliases.split())

lines = []
for name in sorted(terms):
    if name in pantry_spelling:
        full, initials = pantry_spelling[name]
        lines.append(f"{name}\t{full}\t{initials}")
    elif re.fullmatch("[一-鿿]+", name):
        syllables = lazy_pinyin(name)
        lines.append(f"{name}\t{''.join(syllables)}\t{''.join(x[0] for x in syllables)}")
(APP / "resources/dish-pinyin.tsv").write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
print(f"{len(lines)} indexed terms")
