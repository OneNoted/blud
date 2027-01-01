import argparse
import hashlib
import json
import os
import struct
import subprocess
import time
import zlib
from pathlib import Path


class Driver:
    def __init__(self, path, layout):
        self.p = subprocess.Popen(
            [path, layout, "--seed", "17"], stdin=subprocess.PIPE, stdout=subprocess.PIPE
        )
        self.trace = []

    def __enter__(self):
        header = json.loads(self.p.stdout.readline())
        assert header["type"] == "initialized" and header["protocol"] == 0
        self.read()
        return self

    def __exit__(self, *exc):
        self.write({"type": "terminate"})
        assert self.p.wait(timeout=5) == 0

    def write(self, request):
        self.p.stdin.write(json.dumps(request).encode() + b"\n")
        self.p.stdin.flush()

    def read(self, action=None, check=True):
        line = self.p.stdout.readline()
        msg = json.loads(line)
        assert msg["type"] == "state", msg
        self.state = s = msg["state"]
        assert s["did"] == action and s["refused"] == msg.get("not_applied", "")
        assert s["settled"] == msg["settled"] and s["picture"]
        blob, = msg["blobs"]
        data = self.p.stdout.read(blob["bytes"])
        assert data[:8] == b"\x89PNG\r\n\x1a\n" and len(data) == blob["bytes"]
        assert struct.unpack_from(">II", data, 16) == (s["w"], s["h"])
        if check:
            pos = 8
            packed = bytearray()
            while pos < len(data):
                size, tag = struct.unpack_from(">I4s", data, pos)
                end = pos + 8 + size
                assert zlib.crc32(data[pos + 4:end]) == struct.unpack_from(">I", data, end)[0]
                if tag == b"IDAT":
                    packed += data[pos + 8:end]
                pos = end + 4
            assert tag == b"IEND" and zlib.decompress(packed)
            self.trace.append(hashlib.sha256(line + data).digest())
        return s

    def step(self, action, check=True):
        self.write({"type": "apply_action", "action": action})
        return self.read(action, check)

    def press(self, name):
        node = next(n for n in self.state["nodes"] if n["name"] == name)
        return self.step({"Press": {"id": node["id"]}})


def run(path, layout):
    with Driver(path, layout) as d:
        assert d.state["texts"] and d.state["nodes"] and d.state["layers"]
        assert d.step(None)["refused"]
        for action in ({"Scroll": {"x": 160, "y": 360, "dy": 170}}, {"Swipe": {"from": [160, 660], "to": [160, 370], "ms": 240}}):
            assert d.step(action)["scrolls"][0]["at"] > 0
            assert d.step({"Scroll": {"x": 160, "y": 360, "dy": -1500}})["scrolls"][0]["at"] == 0
        badge = next(n["id"] for n in d.state["nodes"] if n["session"] == "badge")
        menu = {"Press": {"id": badge, "button": "right"}} if layout == "desktop" else {"Hold": {"id": badge}}
        s = d.step(menu)
        assert s["layers"][-1] == "menu"
        assert any(n["role"] == "menu" and n["session"] == "badge" for n in s["nodes"])
        assert len(d.step({"Back": {}})["layers"]) == 1
        d.press("Search")
        s = d.step({"Type": {"text": "login"}})
        assert s["world"]["search"] == "login"
        d.step({"Key": {"keys": "backspace"}})
        d.step({"Back": {}})
        if layout == "phone":
            d.press("New session")
            assert {"tag": "android", "summary": "Attach"} in d.press("Attach")["asked"]
            d.step({"Back": {}})
            d.press("Fix login redirect")
        d.press("Reply")
        s = d.step({"Type": {"text": "héllo 🌅"}})
        assert s["world"]["unsent"] == "héllo 🌅"
        assert d.step({"Restart": {}})["world"]["unsent"] == "héllo 🌅"
        s = d.step({"World": {"what": "offline", "computer": "pelican"}})
        assert not next(c for c in s["world"]["computers"] if c["id"] == "pelican")["online"]
        for event, expected in (("question", "waiting"), ("answer", "working"), ("fail", "broken"), ("finish", "quiet")):
            s = d.step({"World": {"what": event, "session": "login"}})
            assert next(c for c in s["world"]["sessions"] if c["id"] == "login")["state"] == expected
        ids = {x["id"] for x in s["world"]["sessions"]}
        s = d.step({"World": {"what": "new", "session": "login"}})
        added, = [x["id"] for x in s["world"]["sessions"] if x["id"] not in ids]
        s = d.step({"World": {"what": "gone", "session": added}})
        assert {x["id"] for x in s["world"]["sessions"]} == ids
        s = d.step({"Resize": {"w": 665, "h": 1080}})
        assert (s["w"], s["h"]) == (665, 1080)
        before = s["picture"]
        s = d.step({"Press": {"id": "stale"}})
        assert s["refused"] and s["picture"] == before
        d.step({"World": {"what": "slow"}})
        s = d.step({"Wait": {"ms": 11000}})
        assert not s["settled"] and any(w["ms"] >= 11000 for w in s["waits"])
        return d.trace


def benchmark(path, layout, steps):
    with Driver(path, layout) as d:
        search = next(n for n in d.state["nodes"] if n["name"] == "Search")
        actions = [
            {"Press": {"id": search["id"]}},
            {"Type": {"text": "login"}},
            {"Key": {"keys": "backspace"}},
            {"Back": {}},
            {"Scroll": {"x": 160, "y": 360, "dy": 220}},
            {"Scroll": {"x": 160, "y": 360, "dy": -220}},
        ]
        start = time.perf_counter()
        for i in range(steps):
            assert not d.step(actions[i % len(actions)], False)["refused"]
        print(f"{layout} {steps / (time.perf_counter() - start):.1f} steps/s on one core")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("driver", type=Path, nargs="?", default="dist/blud-explore")
    parser.add_argument("--bench", type=int, default=0, metavar="STEPS")
    args = parser.parse_args()
    os.sched_setaffinity(0, {min(os.sched_getaffinity(0))})
    for layout in ("desktop", "phone", "phone-open"):
        first = run(args.driver, layout)
        second = run(args.driver, layout)
        assert first == second, (layout, [i for i in range(len(first)) if first[i] != second[i]])
        print(f"{layout} {len(first)} identical states and PNGs")
        if args.bench:
            benchmark(args.driver, layout, args.bench)
