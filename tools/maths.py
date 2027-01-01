import sys
from fontTools import subset
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont, newTable
from fontTools.ttLib.tables._c_m_a_p import CmapSubtable

SOURCE, OUT = sys.argv[1:3]
PRIVATE = 0xF0000
KEPT = [(0x20, 0x7E), (0xA0, 0xFF), (0x131, 0x131), (0x237, 0x237), (0x2C6, 0x2DD), (0x300, 0x338), (0x391, 0x3F6), (0x2010, 0x2057), (0x20D0, 0x20F0), (0x2100, 0x214F), (0x2190, 0x22FF), (0x2300, 0x23E1), (0x25A0, 0x25FF), (0x2660, 0x266F), (0x27C0, 0x27FF), (0x2900, 0x2AFF), (0x1D400, 0x1D7FF)]

options = subset.Options(layout_features=[], hinting=False, notdef_outline=True, name_IDs=[0, 1, 2, 13, 14], drop_tables=["GSUB", "GPOS", "GDEF", "DSIG", "BASE", "FFTM"])
font = subset.load_font(SOURCE, options)
maker = subset.Subsetter(options)
maker.populate(unicodes=[c for a, b in KEPT for c in range(a, b + 1)])
maker.subset(font)

if "CFF " in font:
    shapes, order = font.getGlyphSet(), font.getGlyphOrder()
    glyphs = {}
    for name in order:
        pen = TTGlyphPen(shapes)
        shapes[name].draw(Cu2QuPen(pen, 0.8, reverse_direction=True))
        glyphs[name] = pen.glyph()
    font["loca"], font["glyf"] = newTable("loca"), newTable("glyf")
    font["glyf"].glyphOrder, font["glyf"].glyphs = order, glyphs
    for name in order:
        glyphs[name].recalcBounds(font["glyf"])
        font["hmtx"][name] = (font["hmtx"][name][0], getattr(glyphs[name], "xMin", 0))
    top = font["maxp"]
    top.tableVersion = 0x00010000
    for name in ("maxPoints", "maxContours", "maxCompositePoints", "maxCompositeContours", "maxTwilightPoints", "maxStorage", "maxFunctionDefs", "maxInstructionDefs", "maxStackElements", "maxSizeOfInstructions", "maxComponentElements", "maxComponentDepth"):
        setattr(top, name, 0)
    top.maxZones = 1
    font["post"].formatType = 3.0
    font.sfntVersion = "\000\001\000\000"
    del font["CFF "]

known = dict(font.getBestCmap())
known.update({PRIVATE + i: name for i, name in enumerate(font.getGlyphOrder())})
table = CmapSubtable.newSubtable(12)
table.platformID, table.platEncID, table.language, table.cmap = 3, 10, 0, known
low = CmapSubtable.newSubtable(4)
low.platformID, low.platEncID, low.language, low.cmap = 3, 1, 0, {c: n for c, n in known.items() if c < 0xFFFF}
font["cmap"].tables = [low, table]
for row in font["name"].names:
    if row.nameID == 1:
        row.string = "Blud Maths"
font["hhea"].ascent = font["OS/2"].sTypoAscender = font["OS/2"].usWinAscent = 3 * font["head"].unitsPerEm
font["hhea"].descent = font["OS/2"].sTypoDescender = -3 * font["head"].unitsPerEm
font["OS/2"].usWinDescent = 3 * font["head"].unitsPerEm
font["hhea"].lineGap = font["OS/2"].sTypoLineGap = 0
font.save(OUT)
print(len(font.getGlyphOrder()), "glyphs, rises", font["hhea"].ascent / font["head"].unitsPerEm, "falls", font["hhea"].descent / font["head"].unitsPerEm)
