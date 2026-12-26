import sys
from fontTools.ttLib import TTFont
src, out = sys.argv[1:3]
GOOD = [chr(c) for c in range(33, 127) if chr(c) not in '"\\$`{}']
BASE = len(GOOD)
RANGES = [(0x20, 0x530), (0x1E00, 0x1F00), (0x2010, 0x2060), (0x20A0, 0x20C0), (0x2190, 0x21A0)]
UNIT = 1.03 / 0.6 * 1000
fams = [("Inter", "INTER"), ("Geist", "GEIST"), ("AtkinsonHyperlegibleNext", "ATKINSON")]
cuts = ["Regular", "Medium", "Bold", "Italic"]
lines = ["namespace blud.letters", "", f"pub const BASE: u64 = {BASE}", ""]
rank = [255] * 128
for i, c in enumerate(GOOD): rank[ord(c)] = i
for file, name in fams:
    for k, cut in enumerate(cuts):
        f = TTFont(f"{src}/{file}-{cut}.ttf"); cmap = f.getBestCmap(); hm = f["hmtx"]; upm = f["head"].unitsPerEm
        s = ""
        for a, b in RANGES:
            for c in range(a, b):
                g = cmap.get(c); w = 0
                if g is not None and not (0x300 <= c < 0x370): w = round(hm[g][0] / upm * UNIT)
                assert w < BASE * BASE, (file, cut, hex(c), w)
                s += GOOD[w // BASE] + GOOD[w % BASE]
        lines.append(f'pub const {name}_{k}: str = "{s}"')
        print(file, cut, "a", round(hm[cmap[97]][0]/upm*UNIT), "W", round(hm[cmap[87]][0]/upm*UNIT), "space", round(hm[cmap[32]][0]/upm*UNIT), "avg", round(sum(hm[cmap[ord(ch)]][0] for ch in "the quick brown fox jumps over the lazy dog, and then some more words follow")/upm*UNIT/75))
open(out, "w").write("\n".join(lines) + "\n")
print(sum(len(l) for l in lines), "bytes, base", BASE, "good", "".join(GOOD))
