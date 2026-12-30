import argparse
import io
import os
import select
import socket
import struct
import subprocess as sp
import tempfile
from contextlib import ExitStack
from pathlib import Path
from typing import NamedTuple

from PIL import Image, ImageChops


class Drag(NamedTuple):
    start: tuple[int, int]
    end: tuple[int, int]


class Desk:
    def __init__(self, stack, binary, clock, demo, width, height, scale, calm):
        room = Path(stack.enter_context(tempfile.TemporaryDirectory(dir=clock.parent.parent)))
        self.env = {key: str(room) for key in ("HOME", "XDG_RUNTIME_DIR", "TMPDIR")}
        self.env.update(PATH="/usr/bin", LANG="C.UTF-8")
        if calm:
            self.env["GSETTINGS_BACKEND"] = "keyfile"
            sp.run(
                ["gsettings", "set", "org.gnome.desktop.interface", "enable-animations", "false"],
                check=True,
                env=self.env,
            )
        self.extent = width, height
        self.binary = binary
        ready = room / "ready"
        os.mkfifo(ready)
        config = room / "sway"
        config.write_text(f"""output HEADLESS-1 resolution {int(width * scale)}x{int(height * scale)}@175Hz scale {scale}
swaybg_command -
default_border none
focus_follows_mouse no
exec sh -c 'echo "$WAYLAND_DISPLAY $SWAYSOCK" > "$XDG_RUNTIME_DIR/ready"'
""")

        def start(*args, **kw):
            p = stack.enter_context(sp.Popen(args, **kw))
            stack.callback(p.terminate)

        env = dict(self.env, WLR_BACKENDS="headless", WLR_LIBINPUT_NO_DEVICES="1")
        if "WLR_RENDER_DRM_DEVICE" in os.environ:
            env["WLR_RENDER_DRM_DEVICE"] = os.environ["WLR_RENDER_DRM_DEVICE"]
        with os.fdopen(os.open(ready, os.O_RDWR), "rb") as display:
            start("sway", "--unsupported-gpu", "-c", config, env=env)
            if not select.select([display], [], [], 10)[0]:
                raise RuntimeError("private Sway desktop failed to start")
            self.env["WAYLAND_DISPLAY"], self.env["SWAYSOCK"] = display.readline().decode().strip().split(" ", 1)
        start("wtype", "-s", "999999", env=self.env)
        self.sock, child = socket.socketpair(type=socket.SOCK_SEQPACKET)
        stack.enter_context(self.sock)
        self.sock.settimeout(15)
        self.now = 60_000_000_000
        with child:
            start(
                binary,
                cwd=binary.parent,
                pass_fds=[child.fileno()],
                env=dict(self.env, LD_PRELOAD=str(clock), BLUD_STEP_FD=str(child.fileno()), BLUD_DEMO=demo),
            )
        self.wait()
        self.run("seat seat0 cursor set 420 340")
        self.settle(14)

    def wait(self):
        report = self.sock.recv(8)
        if not report:
            raise RuntimeError(f"{self.binary} stopped before the end of the replay")
        (frames,) = struct.unpack("Q", report)
        if frames > 1:
            raise RuntimeError(f"missed {frames - 1} frames")

    def step(self, ns, scroll=None, *, at=None, down=None):
        self.now += ns
        op = 1 if at else 2 if down is not None else 3 if scroll is not None else 0
        self.sock.sendall(struct.pack("Q6I", self.now, op, down or scroll or 0, *(at or (0, 0)), *self.extent))
        self.wait()

    def drag(self, path):
        self.step(100_000_000, at=path.start)
        self.settle(5)
        before = self.shot()
        self.step(4_000_000, down=True)
        x, y = path.start
        dx, dy = path.end[0] - x, path.end[1] - y
        for i in range(1, 11):
            t = i / 10
            t = t * t * (3 - 2 * t)
            self.step(4_000_000, at=(round(x + dx * t), round(y + dy * t)))
        self.step(4_000_000, down=False)
        return before

    def settle(self, n=9):
        for _ in range(n):
            sp.run(
                ["grim", "-t", "ppm", "-g", "0,0 16x16", "-"],
                env=self.env,
                stdout=sp.DEVNULL,
                check=True,
                timeout=5,
            )
            self.step(100_000_000)

    def shot(self):
        data = sp.check_output(["grim", "-t", "ppm", "-"], env=self.env, timeout=5)
        return Image.open(io.BytesIO(data)).convert("RGB")

    def run(self, action):
        if action.startswith("seat "):
            cmd = ["swaymsg", "-q", action]
        elif action.startswith("type "):
            cmd = ["wtype", "-d", "1", action[5:]]
        elif action == "show":
            with sp.Popen(
                [self.binary, "show", "-", "--title", "plan.md"], env=self.env, stdin=sp.PIPE, stdout=sp.DEVNULL
            ) as p:
                try:
                    p.stdin.write(b"# Plan\n\nRead the reply before you start.\n")
                    p.stdin.close()
                    self.settle(36)
                    if p.wait(timeout=2):
                        raise RuntimeError("could not open the file")
                finally:
                    p.terminate()
            return
        else:
            *mods, key = action.split("+")
            cmd = [
                "wtype",
                *[a for m in mods for a in ("-M", m)],
                "-k",
                key,
                *[a for m in reversed(mods) for a in ("-m", m)],
            ]
        sp.run(cmd, check=True, env=self.env, timeout=5)

    def act(self, action):
        if isinstance(action, tuple):
            x, y, *buttons = action
            self.run(f"seat seat0 cursor set {x} {y}")
            self.settle(1)
            for button in buttons:
                self.run(f"seat seat0 cursor press button{button}")
                self.settle(1)
                self.run(f"seat seat0 cursor release button{button}")
        else:
            self.run(action)


def pages(d):
    yield "overview", "alt+o"
    for title, y in zip(
        (
            "pulls",
            "issues",
            "tasks",
            "usage",
            "computers",
            "projects",
            "accounts",
            "appearance",
            "sessions",
            "git",
            "notifications",
            "keys",
            "about",
        ),
        [124, 156, 188, 220, 268, 300, 332, 380, 412, 444, 476, 508, 540],
        strict=True,
    ):
        yield title, (155, y, 1)
    yield "machine-list", (155, 268, 1)
    yield "phone", (1190, 48, 1)
    yield "machines", (147, 268, 1)
    yield "machine", (446, 119, 1)
    yield "look", (155, 380, 1)
    yield "code-font", (1050, 360, 1)
    yield "appearance-back", (164, 378, 1)
    yield "fonts", (1050, 320, 1)
    yield "look-again", (150, 380, 1)
    yield "light", (1076, 100, 1)
    yield "back", (1332, 48, 1)
    yield "session", (117, 470, 1)
    yield "issue", (1405, 55, 1)


def tabs(d):
    yield "chat", (460, 100)
    yield "files", "alt+f"
    yield "source", (1051, 290, 1)
    yield "servers", (715, 55, 1)
    yield "changes", (612, 55, 1)
    yield "agents", (780, 55, 1)
    yield "close", (400, 55, 1)
    yield "panel", "ctrl+shift+b"
    yield "closed", "ctrl+shift+b"
    yield "pull", (1379, 56, 1)
    yield "terminal", (461, 54, 1)
    yield "talk", (402, 54, 1)
    yield "file", "show"


def motion(d):
    yield "list", (195, 540)
    yield "scroll", None, 216
    yield "off", (430, 380)
    yield "panel", "alt+g", 90
    yield "closed", "alt+g"
    yield "row", (145, 524)
    yield "session", "seat seat0 cursor press button1; seat seat0 cursor release button1", 70
    yield "away", (430, 380)
    yield "hide", "ctrl+b", 90


def long(d):
    d.step(60_000_000_000)
    d.settle()
    yield "bottom", (405, 470, 1)
    yield "all-steps", "ctrl+shift+i"
    yield "up", "Page_Up"
    yield "top", "ctrl+Home"
    yield "end", "ctrl+End"
    yield "draft", (870, 614, 1)
    for _ in range(7):
        d.run("type test this with the new setting and check how the answers wrap across several lines. ")
        d.settle(4)
    yield "many", None


def hover(d):
    yield "title", (452, 21)
    yield "tab", (602, 55)
    yield "icon", (1360, 22)
    yield "agent", (682, 347)
    yield "command", (710, 179)
    yield "message", (768, 223)
    yield "reply", (738, 832)
    yield "button", (601, 785)
    yield "choice", (142, 433)
    yield "search", (130, 33)
    yield "status", (113, 65)
    yield "row", (151, 546)
    yield "row-tool", (347, 546)
    yield "menu", (347, 546, 1)
    yield "menu-item", (419, 638)
    yield "closed", "Escape"
    yield "head-menu", "alt+m"
    yield "dismiss", (881, 240, 1)
    yield "working", (75, 67, 1)
    yield "needs", (115, 66, 1)
    yield "new", (160, 65, 1)
    yield "all", (40, 65, 1)
    yield "project", (345, 69, 1)
    yield "project-row", (140, 540)
    yield "finder", "ctrl+k"
    yield "query", "type re"
    yield "match", (411, 280)
    yield "next", "Down"
    yield "cancel", "Escape"
    yield "exit", "Escape"
    yield "start", "ctrl+n"


def wide(d):
    yield "question", (86, 342, 1)
    yield "choices", (1015, 758)
    yield "canvas", "alt+v"
    yield "zoom", "alt+minus"
    yield "more", "alt+minus"
    yield "fit", "alt+w"


def small(d):
    yield "chat", None
    yield "list", "ctrl+b"
    yield "back", "ctrl+b"
    yield "overview", "alt+o"


def narrow(d):
    yield "start", None
    yield "narrow", Drag((377, 460), (302, 460))
    yield "hidden", "ctrl+b"
    yield "shown", "ctrl+b"
    yield "new", "ctrl+n"


def drag(d):
    yield "text", Drag((572, 222), (860, 245))
    d.run("Escape")
    d.settle()
    yield "row", Drag((155, 709), (1380, 405))
    yield "pane", Drag((909, 328), (987, 327))
    yield "sidebar", Drag((377, 360), (313, 360))


def canvas(d):
    d.run("alt+v")
    d.settle()
    yield "window", Drag((790, 120), (936, 192))


def scrollbar(d):
    yield "thumb", Drag((1351, 480), (1351, 240))


def replay(d, plan, reference):
    previous = None
    for name, action, *frames in plan(d):
        if isinstance(action, Drag):
            previous = d.drag(action)
        elif action:
            d.act(action)
        for k in range(frames[0] if frames else 0):
            scroll = (8 if k < 22 else 0) if name == "scroll" and k <= 22 else None
            d.step(1_000_000_000 // 175, scroll)
            yield f"{name}-{k:03}", d.shot()
        d.settle()
        current = d.shot()
        if reference:
            if previous is None and current.convert("L").getextrema()[1] < 100:
                raise RuntimeError(f"empty reference at {name}")
            if (frames or isinstance(action, Drag)) and mask(previous, current).histogram()[255] < 2500:
                raise RuntimeError(f"reference did not move at {name}")
        previous = current
        yield name, current


def mask(old, new):
    if old.size != new.size:
        raise RuntimeError(f"display size changed from {old.size} to {new.size}")
    r, g, b = ImageChops.difference(old, new).split()
    return ImageChops.lighter(ImageChops.lighter(r, g), b).point(lambda v: 255 if v else 0)


def compare(out, name, old, new, keep):
    if not keep and old == new:
        return 0
    changed = mask(old, new)
    count = changed.histogram()[255]
    if count or keep:
        folder = out / name
        folder.mkdir()
        old.save(folder / "old.png", compress_level=1)
        new.save(folder / "new.png", compress_level=1)
        if count:
            marked = new.convert("L").convert("RGB")
            marked.paste((255, 0, 65), mask=changed)
            marked.save(folder / "marked.png", compress_level=1)
    return count


PLANS = {
    tabs: ("crew", 1440, 900, 1),
    pages: ("crew", 1440, 900, 1),
    long: ("real", 1440, 680, 1),
    hover: ("crew", 1440, 900, 1),
    wide: ("crew", 2304, 960, 1.5),
    small: ("crew", 540, 720, 2),
    narrow: ("crew", 1152, 768, 1.5),
    drag: ("crew", 1440, 900, 1),
    canvas: ("crew", 1440, 900, 1),
    scrollbar: ("steps-full-done", 1600, 720, 1),
    motion: ("crew", 1440, 900, 1),
}


def main():
    parser = argparse.ArgumentParser(
        description="Compare Blud demos on two private Sway desktops using a scripted 175 Hz clock. Requires Wayland headers, cc, grim, wtype and Pillow."
    )
    parser.add_argument("old", type=Path)
    parser.add_argument("new", type=Path)
    parser.add_argument("out", type=Path, help="new directory for pixel counts and mismatched pictures")
    parser.add_argument("plans", nargs="*", help="default is all of " + ", ".join(p.__name__ for p in PLANS))
    parser.add_argument("--keep", action="store_true", help="also save matching picture pairs")
    parser.add_argument("--calm", action="store_true", help="disable animations for settled pictures only")
    args = parser.parse_args()
    unknown = set(args.plans) - {p.__name__ for p in PLANS}
    if unknown:
        parser.error("unknown plans " + ", ".join(unknown))
    args.out.mkdir(parents=True)
    errors = 0
    with (
        tempfile.TemporaryDirectory(dir=os.environ.get("TMPDIR", args.out)) as tmp,
        (args.out / "results.txt").open("w") as log,
    ):
        clock = Path(tmp).resolve() / "clock.so"
        source = Path(__file__).with_name("clock.c")
        sp.run(["cc", "-shared", "-fPIC", "-o", clock, source, "-lwayland-client", "-ldl"], check=True)
        for plan, settings in PLANS.items():
            if args.plans and plan.__name__ not in args.plans:
                continue
            with ExitStack() as stack:
                calm = args.calm and plan != motion
                runs = [
                    replay(Desk(stack, binary.resolve(), clock, *settings, calm), plan, i == 0)
                    for i, binary in enumerate((args.old, args.new))
                ]
                for (n, old), (m, new) in zip(*runs, strict=True):
                    if n != m:
                        raise RuntimeError(f"scripts diverged at {n} and {m}")
                    name = f"{plan.__name__}-{n}"
                    pixels = compare(args.out, name, old, new, args.keep)
                    for stream in (log, None):
                        print(name, pixels, file=stream, flush=True)
                    errors += bool(pixels)
    return int(errors > 0)


if __name__ == "__main__":
    raise SystemExit(main())
