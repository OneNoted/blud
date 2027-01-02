import re, sys, math
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.svgLib.path import parse_path
from pathops import Path, LineCap, LineJoin, simplify

SOURCE, FONT, CODE = sys.argv[1:4]
UNIT, STROKE, BASE, MID = 64, 1.25, 13, 8
LEANS = {"play"}

def shape(row):
    name, line, rings, dots, fill, needle = row.split("|")
    whole = Path()
    pen = whole.getPen()
    for d in filter(None, (line, needle)):
        p = Path()
        parse_path(d, p.getPen())
        p.stroke(STROKE, LineCap.ROUND_CAP, LineJoin.ROUND_JOIN, 4)
        p.convertConicsToQuads()
        p.simplify(fix_winding=True)
        p.draw(pen)
    def circle(x, y, r):
        p, k = Path(), 0.5522847498 * r
        q = p.getPen()
        q.moveTo((x + r, y))
        q.curveTo((x + r, y + k), (x + k, y + r), (x, y + r))
        q.curveTo((x - k, y + r), (x - r, y + k), (x - r, y))
        q.curveTo((x - r, y - k), (x - k, y - r), (x, y - r))
        q.curveTo((x + k, y - r), (x + r, y - k), (x + r, y))
        q.closePath()
        return p
    for x, y, r in (map(float, c.split(",")) for c in rings.split()):
        p = circle(x, y, r)
        p.stroke(STROKE, LineCap.ROUND_CAP, LineJoin.ROUND_JOIN, 4)
        p.convertConicsToQuads()
        p.simplify(fix_winding=True)
        p.draw(pen)
    for x, y, r in (map(float, c.split(",")) for c in dots.split()):
        circle(x, y, r).draw(pen)
    if fill:
        parse_path(fill, pen)
    whole.simplify(fix_winding=True)
    left, top, right, low = whole.bounds
    x, y = 0 if name in LEANS else MID - (left + right) / 2, MID - (top + low) / 2
    out = TTGlyphPen(None)
    whole.transform(UNIT, 0, 0, -UNIT, x * UNIT, (BASE - y) * UNIT).draw(Cu2QuPen(out, 0.6, reverse_direction=False))
    return name, out.glyph()

rows = open(SOURCE).read().splitlines()[1:]
glyphs = dict(map(shape, rows))
names = list(glyphs)
order = [".notdef"] + names
em = 16 * UNIT
b = FontBuilder(em, isTTF=True)
b.setupGlyphOrder(order)
b.setupCharacterMap({0xE000 + i: n for i, n in enumerate(names)})
b.setupGlyf({".notdef": TTGlyphPen(None).glyph(), **glyphs})
table = b.font["glyf"]
for n in order:
    table[n].recalcBounds(table)
b.setupHorizontalMetrics({n: (em, getattr(table[n], "xMin", 0) or 0) for n in order})
b.setupHorizontalHeader(ascent=BASE * UNIT, descent=-(16 - BASE) * UNIT)
b.setupNameTable({"familyName": "blud Signs", "styleName": "Regular"})
b.setupOS2(sTypoAscender=BASE * UNIT, sTypoDescender=-(16 - BASE) * UNIT, usWinAscent=BASE * UNIT, usWinDescent=(16 - BASE) * UNIT)
b.setupPost()
b.save(FONT)
camel = lambda n: "".join(w.capitalize() for w in n.split("-"))
with open(CODE, "w") as f:
    f.write("namespace front.sign\n\n@derive(Copy, Eq, Show)\npub enum Sign {\n")
    f.writelines(f"    {camel(n)}\n" for n in names)
    f.write("}\n\npub fn Sign.mark(s: Sign) -> str {\n    match s {\n")
    f.writelines(f'        .{camel(n)} => "\\u{{{0xE000 + i:x}}}"\n' for i, n in enumerate(names))
    f.write("    }\n}\n")
print(len(names), "signs")
