"""Check the two pantry fonts. To extend them, pass --source path/to/NotoSerifSC-VF.ttf.
Requires fonttools only on the build machine. Keep original licensing and project family names.
"""
import argparse
from pathlib import Path
import re
from io import BytesIO

from fontTools.ttLib import TTFont


APP = Path(__file__).resolve().parents[1] / "android/app/src/main"
UI = APP / "java/com/lingchu/aichef/ui"


def required_characters():
    # The picker uses a system font for free text. Its named cards use the bundled text face.
    labels = set(" 0123456789（）？：，。、！…·AI")
    for path in (UI / "screens").glob("Pantry*.kt"):
        for literal in re.findall(r'"([^"\n]*)"', path.read_text("utf-8")):
            labels.update(ch for ch in literal if "\u3400" <= ch <= "\u9fff")
    routes = (UI / "MainViewModel.kt").read_text("utf-8")
    for name in ("AppTab", "MealRoute"):
        fields = routes.split("enum class " + name, 1)[1].split("}", 1)[0]
        for label in re.findall(r'\("([^"]+)"\)', fields):
            labels.update(label)
    text = labels.copy()
    for line in (APP / "resources/pantry.tsv").read_text("utf-8").splitlines():
        if line and not line.startswith("#"):
            name, group, _, aliases, *_ = line.split("\t")
            text.update(name + group + aliases)
    return {"pantry_display": (710, labels), "pantry_text": (555, text)}


def extend(source, old, weight, codepoints):
    from fontTools import subset
    from fontTools.varLib.instancer import instantiateVariableFont

    font = TTFont(source, recalcTimestamp=False)
    assert font["name"].getDebugName(5) == old["name"].getDebugName(5), "Check source font version"
    assert font["name"].getDebugName(1) == "Noto Serif SC"
    options = subset.Options()
    options.name_IDs = ["*"]
    options.name_languages = ["*"]
    options.layout_features = ["*"]
    subsetter = subset.Subsetter(options=options)
    subsetter.populate(unicodes=codepoints | set(old.getBestCmap()))
    subsetter.subset(font)
    instantiateVariableFont(font, {"wght": weight}, inplace=True)
    font["name"] = old["name"]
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
        print(f"{stem} covers {len(chars)} required characters at weight {weight}")
    for path, font in pending.items():
        font.save(path)


if __name__ == "__main__":
    main()
