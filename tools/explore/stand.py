#!/usr/bin/env python3
import json
import random
import sys

ROW = 44
STATES = {"answer": "working", "question": "waiting", "finish": "quiet", "fail": "broken"}
TITLES = ["Repair the login redirect", "Retry uploads", "Write the guide", "Compare prices", "Sort the photos", "Plan the garden", "Tidy the shelves", "Measure the cellar"]


class Stand:
    def __init__(self, layout, size, seed, fault):
        self.phone = layout != "desktop"
        self.layout, (self.w, self.h), self.fault = layout, size, fault
        dice = random.Random(seed)
        self.now, self.pointer, self.drew, self.settled = 0, None, 0, True
        self.computers = [{"id": "", "name": "oak", "online": True}, {"id": "birch", "name": "birch", "online": False}]
        self.projects = [{"id": "p1", "name": "Summit", "computer": ""}, {"id": "p2", "name": "Garden", "computer": "birch"}]
        self.sessions = [self.session(f"s{i}", dice.choice(["p1", "p2"]) if i > 3 else ["p1", "p2"][i % 2], t, dice.choice(["quiet", "working", "waiting"])) for i, t in enumerate(TITLES + [f"{t} {more}" for more in ("again", "later", "for good") for t in TITLES])]
        self.open, self.page, self.search, self.keys = "s0", not self.phone, "", ""
        self.replies, self.waits = {}, []
        self.about, self.folded, self.wrap, self.details, self.at = None, set(), False, False, 0
        self.chosen = self.left = False
        self.was = 0
        self.pressed, self.turned, self.shift, self.asked, self.said = "", False, 0, [], []

    def session(self, id, project, title, state):
        computer = next(p["computer"] for p in self.projects if p["id"] == project)
        return {"id": id, "project": project, "computer": computer, "parent": "", "title": title, "state": state, "settled": False}

    @property
    def reply(self):
        return self.replies.get(self.open, "")

    @reply.setter
    def reply(self, words):
        self.replies[self.open] = words

    def found(self):
        words = self.search.lower().split()
        return [s for s in self.sessions if not s["settled"] and all(w in s["title"].lower() for w in words)]

    def rows(self):
        if self.search:
            extra = [s for s in self.sessions if not s["settled"] and s not in self.found()][:1] if self.fault == "aResultDoesNotSayWhy" else []
            return [("s", s) for s in self.found()[self.fault == "aSearchMissesASession":] + extra]
        rows = []
        for p in self.projects:
            own = [s for s in self.sessions if s["project"] == p["id"] and not s["settled"]]
            away = not next(c["online"] for c in self.computers if c["id"] == p["computer"])
            if not own or (away and self.fault == "aSessionIsMissing"):
                continue
            rows.append(("p", p))
            if self.fault == "aHeadingVanishes" and p["id"] == "p2" and self.now // 100 % 5 == 0:
                rows = [r for r in rows if r[1] is not p]
            if p["id"] not in self.folded:
                if self.turned:
                    own.reverse()
                rows += [("s", s) for s in own]
                if self.fault == "aSessionIsListedTwice":
                    rows.append(("x", own[0]))
        if self.fault == "aSessionStandsUnderAnotherProject" and len(rows) > 4:
            rows.append(rows.pop(1))
        return rows

    def side(self):
        return self.w if self.phone else 292

    def room(self):
        return self.h - 60

    def most(self):
        return max(0, len(self.rows()) * ROW - self.room())

    def layers(self):
        base = ["list"] if self.phone and not self.page else ["page"]
        return base + (["menu"] if self.about else [])

    def scene(self):
        nodes, texts = [], []
        front = len(self.layers()) - 1

        def node(id, role, name, at, up="", layer=0, clip=None, **more):
            x, y, w, h = at
            if clip:
                top, end = max(y, clip[1]), min(y + h, clip[1] + clip[3])
                seen = [x, top, w, end - top]
            else:
                seen = [x, y, min(w, self.w - x), min(h, self.h - y)]
            if seen[2] <= 0 or seen[3] <= 0:
                return False
            hot = bool(self.pointer and layer == front and seen[0] <= self.pointer[0] <= seen[0] + seen[2] and seen[1] <= self.pointer[1] <= seen[1] + seen[3])
            if self.phone:
                hot = self.fault == "thePhoneShowsAPointer" and self.pressed == id
            n = {"id": id, "role": role, "name": name, "at": at, "seen": seen, "on": False, "off": False, "hot": hot, "down": self.fault == "somethingStaysPressed" and self.pressed == id, "keys": self.keys == id, "text": "", "up": up, "layer": layer, "session": "", "project": ""}
            n.update(more)
            nodes.append(n)
            return True

        def text(words, x, y, up, layer=0, h=16, cut=False):
            texts.append({"text": words, "at": [x, y, len(words) * (20 if self.fault == "wordsRunOut" else 7), h], "base": y + h - 4, "up": up, "cut": cut, "short": False, "layer": layer})

        small = 30 if self.fault == "tooSmallToTap" else ROW
        if not self.phone or not self.page:
            node("search", "field", "Search", [0, 0, self.side() - 100, 44], text=self.search)
            node("new", "button", "New session", [self.side() - 96, 0, 96, small])
            box = [0, 60, self.side(), self.room()]
            node("rows", "scroll", "Sessions", box)
            for i, (kind, t) in enumerate(self.rows()):
                tall = ROW + (4 if self.fault == "rowsDiffer" and i == 2 else 0)
                y = 60 + i * ROW - self.at + self.shift
                id = kind + t["id"]
                if kind == "p":
                    if node(id, "row", t["name"], [0, y, self.side(), ROW], "rows", clip=box, project=t["id"], on=t["id"] in self.folded):
                        text(t["name"], 12, y + 14, id)
                else:
                    state = "session" if self.fault == "newsIsSilent" else t["state"]
                    if node(id, "row", t["title"], [0, y, self.side(), tall], "rows", clip=box, session=t["id"], on=t["id"] == self.open):
                        text(t["title"], 32, y + 14, id)
                        node("sign" + id, "sign", state, [8, y + 14 + (4 if self.fault == "aRowIsCrooked" else 0), 16, 16], id, clip=box)
        if not self.phone or self.page:
            x = 0 if self.phone else 292
            node("wrap", "switch", "Wrap lines", [x + 10, 60, 120, ROW], on=self.wrap)
            node("details", "button", "Hide details" if self.details else "Show details", [x + (100 if self.fault == "twoThingsOverlap" else 140), 60, 120, ROW])
            name = "S e n d i t n o w" if self.fault == "aNameIsSpelledOut" else "Send"
            title = next((s["title"] for s in self.sessions if s["id"] == self.open), "No session")
            text(title, x + 10, 20, "", cut=self.fault == "somethingIsCut")
            if self.fault == "wordsOverlap":
                text("2 files changed", x + 20, 24, "")
            if self.details or self.left:
                text("Started on Monday" + "y" * self.left, x + 10, 120, "")
            if self.fault == "wordsLieOnAButton":
                text("2 files", x + 30, 80, "")
            reach = 20 if self.fault == "somethingLiesOutside" else 0
            node("send", "button", name, [self.w - 90 + reach, self.h - 60, 80, ROW], off=self.reply == "")
            node("reply", "field", "Reply", [x + 10, self.h - 60, self.w - x - 110, ROW], text=self.reply)
        if self.about:
            kind, t = self.about
            entries = self.entries()
            x, y = 20, min(100, max(0, self.h - len(entries) * ROW)) if self.fault != "aMenuEntryIsOutOfReach" else self.h - 60
            node("menu", "menu", "Menu", [x, y, 200, max(40, ROW * len(entries))], "", front, **({"session": t["id"]} if kind == "s" else {"project": t["id"]}))
            for i, e in enumerate(entries):
                node("menu/" + e, "button", e, [x, y + i * ROW, 200, ROW], "menu", front, off=e == "Settle" and self.fault == "aMenuEntryIsGreyWithoutWords")
                text(e, x + 12, y + i * ROW + 14, "menu/" + e, front)
        return nodes, texts

    def entries(self):
        kind, t = self.about
        if self.fault == "aMenuIsEmpty":
            return []
        if kind == "p":
            return ["New session", "Rename project"]
        return ["New session", "Rename", "Settle"] if self.fault != "menusDiffer" or t["id"][-1] in "13579" else ["Rename", "Settle"]

    def state(self, did, refused):
        nodes, texts = self.scene()
        world = {"computers": self.computers, "projects": self.projects, "sessions": self.sessions, "open": self.open, "unsent": self.reply, "search": self.search, "results": [t["id"] for k, t in self.rows() if k == "s"] if self.search else []}
        listed = not self.phone or not self.page
        scrolls = [{"id": "rows", "at": self.at, "most": self.most(), "view": self.room()}] if listed else []
        s = {"layout": self.layout, "w": self.w, "h": self.h, "now": self.now, "settled": self.settled, "layers": self.layers(), "nodes": nodes, "texts": texts, "scrolls": scrolls, "world": world, "asked": self.asked, "said": self.said, "did": did, "refused": refused, "pointer": self.pointer, "drew": self.drew, "waits": self.waits}
        s["picture"] = str(hash(json.dumps([nodes, texts])))
        return s

    def press(self, id, button):
        self.keys = id if id in ("search", "reply") else ""
        kind, rest = id[0], id[1:]
        kind = "s" if kind == "x" else kind
        thing = next((t for t in self.sessions + self.projects if t["id"] == rest), None)
        if id == "wrap":
            self.wrap = not self.wrap
        elif id == "details":
            if self.fault != "aPressDoesNothing":
                self.left += self.details and self.fault == "somethingDoesNotClose"
                self.details = not self.details
        elif id == "send" and self.reply:
            self.asked.append({"tag": "send", "summary": self.reply})
            self.reply = ""
        elif id == "new":
            self.asked.append({"tag": "new", "summary": ""})
        elif id.startswith("menu/"):
            self.asked.append({"tag": id[5:], "summary": self.about[1]["id"]})
            self.about = None
        elif thing and button == "right":
            self.about = (kind, thing)
        elif thing and kind == "p":
            self.folded ^= {rest}
        elif thing:
            shown = [s["id"] for s in self.sessions if not s["settled"]]
            self.go(shown[(shown.index(rest) + 1) % len(shown)] if self.fault == "anotherSessionOpens" else rest)
            self.page = True

    def go(self, to):
        if self.fault == "wordsAreLost" and to != self.open:
            self.replies = {}
        self.open = to

    def out(self):
        if self.about:
            self.about = None
        elif self.keys:
            self.keys = ""
        elif self.phone and self.page and self.fault != "backDoesNotLeadOut":
            self.page = False
            if self.fault == "backLosesThePlace":
                self.at += ROW if self.at < self.most() / 2 else -ROW

    def write(self, change):
        name = {"search": "search", "reply": "reply"}.get(self.keys)
        if name:
            before = getattr(self, name)
            if name == "search" and not before:
                self.was = self.at
            setattr(self, name, change(before))
            if name == "search" and self.fault == "searchChangesMore":
                self.go(next(s["id"] for s in self.sessions if s["id"] != self.open))
            if name == "search" and before and not self.search:
                self.at = self.was
                self.turned = self.fault == "searchLosesTheList" and not self.turned

    def world(self, what, computer=None, session=None):
        for c in self.computers:
            if c["id"] == computer and what in ("online", "offline"):
                c["online"] = what == "online"
        for s in list(self.sessions):
            if s["id"] == session:
                s["state"] = STATES.get(what, s["state"])
                s["settled"] = s["settled"] or what == "settle"
                if what == "gone" and len(self.sessions) > 3:
                    self.sessions.remove(s)
                    self.about = None
        if what == "new":
            self.sessions.append(self.session(f"s{self.now}", "p1", "A new idea", "working"))

    def act(self, did):
        self.now += 100
        self.asked, self.said, self.pressed, self.shift, self.drew, self.settled = [], [], "", 0, 0, True
        (kind, a), = did.items()
        if kind in ("Press", "Hold", "Hover"):
            n = next((n for n in self.scene()[0] if n["id"] == a["id"]), None)
            if not n:
                return "It is gone."
            x, y, w, h = n["seen"]
            self.pointer = None if self.phone else [x + w / 2, y + h / 2]
            if kind == "Hover":
                self.shift = 5 if self.fault == "theListJumps" else 0
            else:
                self.pressed = n["id"]
                self.press(n["id"], "right" if kind == "Hold" else a.get("button", "left"))
        elif kind in ("Scroll", "Swipe"):
            x, y = a["from"] if kind == "Swipe" else (a["x"], a["y"])
            by = a["dy"] if kind == "Scroll" else a["from"][1] - a["to"][1]
            self.pointer = None if self.phone else [x, y]
            if not self.about and x < self.side() and not (self.phone and self.page):
                self.at += by
            if self.fault == "scrollingPresses" and not self.about and self.rows():
                self.wrap = not self.wrap
                self.about = self.rows()[0]
        elif kind == "Type":
            self.write(lambda t: ("" if self.chosen else t) + (a["text"][:-1] if self.fault == "typingGoesAstray" else a["text"]))
        elif kind == "Key":
            if a["keys"] == "escape":
                self.out()
            elif a["keys"] == "backspace":
                self.write(lambda t: "" if self.chosen else t[:-1])
            elif a["keys"] == "ctrl+backspace":
                self.write(lambda t: "")
            elif a["keys"] == "ctrl+a":
                self.chosen = self.keys != ""
        elif kind == "Back":
            self.out()
        elif kind == "Resize":
            self.w, self.h = a["w"], a["h"]
        elif kind == "Wait":
            self.now += a["ms"]
            self.drew = 7 if self.fault == "itDoesNotRest" else 0
            for s in self.sessions:
                if s["state"] == "working" and self.fault == "itDoesNotRest":
                    s["state"] = "quiet"
        elif kind == "Restart":
            pass
        elif kind == "World":
            self.world(**a)
        self.chosen = self.chosen and kind in ("Hover", "Wait", "World", "Scroll") or a.get("keys") == "ctrl+a" and self.keys != ""
        self.waits = [{"tag": "projects.read", "ms": 11000}] if kind == "Wait" and a["ms"] > 10000 and self.fault == "itWaitsWithoutWords" else []
        if self.fault != "aScrollRestsPastItsEnd":
            self.at = max(0, min(self.at, self.most()))
        return ""


def main():
    layout, seed = sys.argv[1], int(sys.argv[2])
    fault = sys.argv[3] if len(sys.argv) > 3 else ""
    stand = Stand(layout, (1280, 800) if layout == "desktop" else (411, 760), seed, fault)

    def say(message):
        sys.stdout.write(json.dumps(message) + "\n")
        sys.stdout.flush()

    say({"type": "initialized", "protocol": 0, "name": "stand"})
    say({"type": "state", "state": stand.state(None, "")})
    for line in sys.stdin:
        message = json.loads(line)
        if message["type"] == "terminate":
            return
        refused = stand.act(message["action"])
        reply = {"type": "state", "state": stand.state(message["action"], refused)}
        if refused:
            reply["not_applied"] = refused
        say(reply)


main()
