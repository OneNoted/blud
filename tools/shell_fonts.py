import sys
from fontTools import subset
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont

FONTS, SYMBOLS, CODE = sys.argv[1:4]

for style in ("Regular", "Bold", "Italic"):
    f = TTFont(f"{FONTS}/JetBrainsMono-{style}.ttf")
    f["glyf"][".notdef"] = TTGlyphPen(None).glyph()
    for table in ("GSUB", "GPOS"):
        if table in f:
            for r in f[table].table.FeatureList.FeatureRecord:
                if r.FeatureTag in ("calt", "liga", "clig", "dlig"):
                    r.Feature.LookupListIndex, r.Feature.LookupCount = [], 0
    for n in f["name"].names:
        if n.nameID in (1, 3, 4, 6, 16):
            f["name"].setName("BludShell" + ("" if n.nameID in (1, 16) else "-" + style), n.nameID, n.platformID, n.platEncID, n.langID)
    f.save(f"{FONTS}/Shell-{style}.ttf")
    if style == "Regular":
        has, runs = f.getBestCmap(), []
        for c in range(0x2010, 0x2C00):
            if c in has:
                if runs and runs[-1][1] == c - 1: runs[-1][1] = c
                else: runs.append([c, c])
        pairs = ", ".join(f"(0x{a:x}, 0x{b:x})" for a, b in runs)
        open(CODE, "w").write(f"namespace front.term\n\nconst COVERED: [(u32, u32); {len(runs)}] = [{pairs}]\n\npub fn covered(cp: u32) -> bool {{\n    for r in COVERED {{ if cp <= r.1 {{ return cp >= r.0 }} }}\n    false\n}}\n")

f = TTFont(SYMBOLS)
keep = [c for c in f.getBestCmap() if 0xE000 <= c <= 0xF8FF or c >= 0xF0000 or 0x2300 <= c <= 0x2BFF]
o = subset.Options(hinting=False, layout_features=[], notdef_outline=True, glyph_names=False, desubroutinize=True)
s = subset.Subsetter(o)
s.populate(unicodes=keep)
s.subset(f)
f.save(f"{FONTS}/ShellSigns.ttf")
