import json, sys
from fontTools import subset
from fontTools.ttLib import TTFont
font, info, out, code = sys.argv[1:5]
SIGNS = """talk:message-square agent:bot pull:git-pull-request merged:git-merge closed:git-pull-request-closed draft:git-pull-request-draft issue:circle-dot solved:circle-check file:file-text diff:file-diff folder:folder
web:globe terminal:terminal branch:git-branch tree:folder-tree up:arrow-up down:arrow-down server:server computer:monitor phone:smartphone cloud:cloud gone:wifi-off done:check failed:x busy:loader waits:clock asks:circle-alert
paused:pause stopped:square shield:shield-check half_shield:shield-half auto_shield:shield-ellipsis open_shield:shield-off mind:brain enter:corner-down-left steps:list-todo eye:eye link:link users:users limit:gauge queue:list-end quote:quote back:arrow-left plan:map columns:columns-2 commit:git-commit-horizontal more:chevron-down again:rotate-ccw""".split()
names = json.load(open(info))
points = {n: int(names[i]["encodedCode"].strip("\\"), 16) for n, i in (s.split(":") for s in SIGNS)}
f = TTFont(font)
for t in ("GSUB", "GPOS", "GDEF"):
    if t in f: del f[t]
o = subset.Options(); o.layout_features = []; o.name_IDs = [0, 1, 2, 13, 14]; o.notdef_outline = True; o.hinting = False
s = subset.Subsetter(o); s.populate(unicodes=points.values()); s.subset(f); f.save(out)
lines = ["namespace blud.glyph", ""] + [f'pub const {n.upper()}: str = "\\u{{{p:x}}}"' for n, p in points.items()]
open(code, "w").write("\n".join(lines) + "\n")
print(len(points), "signs", f["head"].unitsPerEm, "per em", {f["hmtx"][g][0] for g in f.getBestCmap().values()}, f["hhea"].ascent, f["hhea"].descent)
