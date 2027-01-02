import hashlib
import json
import os
import subprocess
import sys

targets = """
front hand t3 wire line next works phone pkg/bus pkg/cell pkg/clip pkg/eye pkg/film pkg/glass
pkg/leaf pkg/marks pkg/page pkg/picture pkg/qr pkg/seal pkg/steer pkg/vim
""".split()
groups = {
    "network": ["t3", "wire", "line"],
    "desktop": ["next", "works"],
    "phone": ["hand", "phone"],
    "browser": ["pkg/page"],
    "packages": [root for root in targets if root.startswith("pkg/") and root != "pkg/page"],
}
front = [f"front-{i}" for i in range(1, 7)]
seconds = {
    "front.using it at random with odd letters": 8,
    "front.any keys in any order,": 8,
    "front.carrying anything anywhere at random": 7,
    "front.what an agent writes into a field": 5,
    "front.no key, no question": 3,
    "front.any keys in any order never stop it without Vim": 3,
}


def blood(*args):
    run = subprocess.run(["blood", "test", "--json", *args], stdout=subprocess.PIPE)
    try:
        result = json.loads(run.stdout)
    except ValueError:
        sys.stdout.buffer.write(run.stdout)
        sys.exit(run.returncode or 1)
    if run.returncode or not result["ok"]:
        for row in result.get("choices", []):
            observation = row.get("observation") or {}
            if observation.get("stop") != "Complete":
                print(row["name"], row.get("refusal"), observation, flush=True)
        result.pop("choices", None)
        sys.exit(json.dumps(result, indent=2))
    if result["omitted"] or result["refused"] or result["skipped"]:
        sys.exit("Incomplete Blood test selection")
    count = result["listed"] if result["listing"] else result["executed"]
    if count != len(result["choices"]):
        sys.exit("Missing results in Blood test report")
    return sorted((t["path"], t["name"]) for t in result["choices"])


def own(name, path):
    return any(path.startswith(root + "/") for root in groups.get(name, ["front"]))


def split(tests):
    parts = {name: [] for name in front}
    load = dict.fromkeys(front, 0)
    for path, label in tests:
        cost = next((s for prefix, s in seconds.items() if label.startswith(prefix)), 0)
        if cost:
            name = min(load, key=load.get)
            load[name] += cost
        else:
            name = front[int(digest(label), 16) % len(front)]
        parts[name].append((path, label))
    return parts


def digest(tests):
    return hashlib.sha256(json.dumps(tests).encode()).hexdigest()


def expected():
    tests = blood("--list", *targets)
    parts = {name: [] for name in groups}
    shared = []
    for path, test in tests:
        if path.startswith("front/"):
            shared.append((path, test))
        else:
            name, = [name for name in groups if own(name, path)]
            parts[name].append((path, test))
    parts.update(split(shared))
    print(f"Blood listed {len(tests)} tests")
    for name, rows in parts.items():
        print(f"{name}: {len(rows)}")
    return json.dumps({name: digest(rows) for name, rows in parts.items()})


def run(name):
    if name in front:
        tests = split(blood("--list", "front"))[name]
        args = ["front", "--exact", *(arg for _, label in tests for arg in ("-k", label))]
    else:
        args = groups[name]
    actual = blood("--timeout=120", "--all-reaching", *args)
    print(f"Passed {len(actual)} tests")
    return digest([row for row in actual if own(name, row[0])])


if __name__ == "__main__":
    part = sys.argv[1]
    value = expected() if part == "expected" else run(part)
    with open(os.environ["GITHUB_OUTPUT"], "a") as out:
        print(f"{part}={value}", file=out)
