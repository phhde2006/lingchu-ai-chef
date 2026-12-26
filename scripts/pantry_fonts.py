"""Check the two pantry fonts. To extend or rebuild them, pass --source path/to/NotoSerifSC-VF.ttf.
Requires fonttools only on the build machine. Keep original licensing and project family names.
"""
import argparse
from pathlib import Path
from io import BytesIO

from fontTools.ttLib import TTFont


ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "android/app/src/main"
UI = APP / "java/com/lingchu/aichef"


def gb2312_level1_characters() -> set[str]:
    chars: set[str] = set()
    for row in range(16, 56):
        for col in range(1, 95):
            if row == 55 and col > 89:
                continue
            chars.add(bytes([0xA0 + row, 0xA0 + col]).decode("gb2312"))
    return chars


def repo_cjk_characters(paths) -> set[str]:
    chars: set[str] = set()
    for path in paths:
        text = path.read_text("utf-8")
        chars.update(ch for ch in text if "\u3400" <= ch <= "\u9fff")
    return chars


def required_characters():
    # Cover ASCII, CJK punctuation, all 3,755 GB2312 Level-1 common Chinese characters,
    # and every CJK glyph used anywhere in Kotlin UI/data sources, recipes, and rules.
    ascii_printable = {chr(cp) for cp in range(0x20, 0x7F)}
    punctuation = set(" 0123456789（）？：，。、！…·「」『』【】—～·＋－×÷％℃“”‘’；《》〈〉")
    common_cjk = gb2312_level1_characters()
    kt_cjk = repo_cjk_characters(UI.rglob("*.kt"))
    data_files = [
        APP / "assets/home-recipes.json",
        ROOT / "contracts/food/lingchu-rules.json",
        ROOT / "contracts/food/dish-search.json",
    ]
    data_cjk = repo_cjk_characters(p for p in data_files if p.exists())

    labels = ascii_printable | punctuation | common_cjk | kt_cjk | data_cjk
    text = labels.copy()
    for line in (APP / "resources/pantry.tsv").read_text("utf-8").splitlines():
        if line and not line.startswith("#"):
            name, group, _, aliases, *_ = line.split("\t")
            text.update(ch for ch in (name + group + aliases) if not ch.isspace())
    return {"pantry_display": (710, labels), "pantry_text": (555, text)}


def extend(source, old, weight, codepoints):
    from fontTools import subset
    from fontTools.varLib.instancer import instantiateVariableFont

    font = TTFont(source, recalcTimestamp=False)
    family_name = font["name"].getDebugName(1) or ""
    assert family_name.startswith("Noto Serif SC"), f"Unexpected source font family: {family_name}"
    src_version = font["name"].getDebugName(5)
    options = subset.Options()
    options.name_IDs = ["*"]
    options.name_languages = ["*"]
    options.layout_features = ["*"]
    available = set(font.getBestCmap().keys())
    target_cps = (codepoints | set(old.getBestCmap())) & available
    subsetter = subset.Subsetter(options=options)
    subsetter.populate(unicodes=target_cps)
    subsetter.subset(font)
    instantiateVariableFont(font, {"wght": weight}, inplace=True)
    font["name"] = old["name"]
    if src_version:
        for rec in font["name"].names:
            if rec.nameID == 5:
                font["name"].setName(src_version, rec.nameID, rec.platformID, rec.platEncID, rec.langID)
    buf = BytesIO()
    font.save(buf)
    buf.seek(0)
    return TTFont(buf, recalcTimestamp=False)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path)
    args = parser.parse_args()
    pending = {}
    for stem, (weight, chars) in required_characters().items():
        target = APP / "res/font" / (stem + ".ttf")
        old = TTFont(target)
        points = set(map(ord, chars))
        font = old
        if args.source and points - old.getBestCmap().keys():
            font = extend(args.source, old, weight, points)
            pending[target] = font
        missing = (points | set(old.getBestCmap())) - font.getBestCmap().keys()
        if missing:
            raise ValueError(f"{stem} 缺字 {''.join(map(chr, sorted(missing)))}")
        if font["OS/2"].usWeightClass != weight:
            raise ValueError(f"{stem} 字重应为 {weight}")
        print(f"{stem} covers {len(chars)} required characters ({len(font.getBestCmap())} total glyphs) at weight {weight}")
    for path, font in pending.items():
        font.save(path)


if __name__ == "__main__":
    main()
