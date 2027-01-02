#!/usr/bin/env python3
import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass, field
from pathlib import Path

HERE = Path(__file__).resolve().parent
HUNT = HERE / "rules" / "hunt.ts"
KNOWN = HERE / "rules" / "known.json"
SIZES = {"desktop": "1280x800", "phone": "411x960", "phone-open": "884x960"}


@dataclass
class Run:
    trace: Path
    code: int
    steps: int = 0
    faults: dict = field(default_factory=dict)
    broke: str = ""


def read(bombadil, trace):
    steps, faults = 0, {}
    with subprocess.Popen([bombadil, "trace", "--json", trace], stdout=subprocess.PIPE, text=True) as shown:
        for line in shown.stdout:
            steps += 1
            if '"rule":' not in line:
                continue
            state = json.loads(line)
            for cell in state["metadata"]["snapshots"]:
                if cell["name"] == "faults":
                    for f in cell["value"]:
                        faults.setdefault((f["rule"], f["key"]), (state["index"], f["words"]))
    return steps, faults


def explore(bombadil, driver, trace, seconds, spec=HUNT, *more):
    limit = [] if seconds is None else ["--time-limit", f"{seconds}s"]
    command = [bombadil, "external", "test", *more, "--specification", spec, *limit, "--output-path", trace, "--output-path-overwrite", "--", *driver]
    ended = subprocess.run(command, capture_output=True, text=True, errors="replace")
    run = Run(trace, ended.returncode)
    if trace.exists():
        run.steps, run.faults = read(bombadil, trace)
    if ended.returncode not in (0, 2) or run.steps == 0:
        run.broke = "\n".join(ended.stderr.strip().splitlines()[-16:]) or f"exit {ended.returncode}"
    return run


def actions(bombadil, trace):
    shown = subprocess.run([bombadil, "trace", "--json", trace], capture_output=True, text=True, check=True)
    return [json.loads(line)["metadata"]["action"] for line in shown.stdout.splitlines()][1:]


def timed(command, until):
    try:
        return subprocess.run(command, capture_output=True, text=True, errors="replace", timeout=max(1, until - time.monotonic())).stdout
    except subprocess.TimeoutExpired:
        return ""


def shrink(bombadil, driver, fault, trace, short, until):
    rule, key = fault
    spec = short.with_suffix(".ts")
    rules = os.path.relpath(HERE / "rules", spec.parent)
    spec.write_text(f'import {{ neverThis }} from "{rules}/faults.ts";\nexport {{ aPerson }} from "{rules}/hunt.ts";\nexport const wanted = neverThis({json.dumps(rule)}, {json.dumps(key)});\n')
    command = [bombadil, "external", "shrink", "--trace", trace, "--property", "wanted", "--specification", spec, "--output-path", short, "--output-path-overwrite", "--time-limit", "0s", "--calibration-runs", "1", "--confirmation-runs-max", "2", "--", *driver]
    first = [bombadil, "external", "test", "--specification", spec, "--reproduce", trace, "--exit-on-violation", "--output-path", short, "--output-path-overwrite", "--", *driver]
    if "wanted was violated" not in timed(first, until):
        return None
    base = short.with_suffix(".long")
    short.rename(base)
    command[command.index("--trace") + 1] = base
    command[command.index("--time-limit") + 1] = f"{max(1, int(until - time.monotonic()))}s"
    timed(command, until + 20)
    if not short.exists():
        base.rename(short)
    base.unlink(missing_ok=True)
    return actions(bombadil, short)


def picture(bombadil, trace, to):
    folder = to.with_suffix(".shots")
    subprocess.run([bombadil, "trace", "--screenshots", folder, trace], capture_output=True)
    shots = sorted(folder.glob("*.*"), key=lambda p: int(p.stem)) if folder.exists() else []
    if shots:
        shutil.copy(shots[-1], to)
    shutil.rmtree(folder, ignore_errors=True)
    return bool(shots)


def main():
    ask = argparse.ArgumentParser()
    ask.add_argument("driver")
    ask.add_argument("layout", choices=SIZES)
    ask.add_argument("minutes", type=float)
    ask.add_argument("--out", type=Path, required=True)
    ask.add_argument("--seed", type=int, default=1)
    ask.add_argument("--each", type=int, default=45)
    ask.add_argument("--shrink", type=float, default=0.35, metavar="SHARE")
    ask.add_argument("--most", type=int, default=45, metavar="SECONDS")
    told = ask.parse_args()
    bombadil, jobs = os.environ["BOMBADIL"], int(os.environ.get("EXPLORE_JOBS", "4"))
    told.out.mkdir(parents=True, exist_ok=True)
    last = time.monotonic() + told.minutes * 60
    end = last - told.minutes * 60 * told.shrink
    found, broken, steps, runs = {}, [], 0, 0

    def driver(seed):
        return [told.driver, told.layout, SIZES[told.layout], str(seed)]

    def worker(first):
        done, seed = [], first
        while (left := end - time.monotonic()) > 5 or not done:
            run = explore(bombadil, driver(seed), told.out / f"{told.layout}-{seed}.bin", max(5, int(min(told.each, left))))
            done.append((seed, run))
            seed += jobs
        return done

    with ThreadPoolExecutor(jobs) as pool:
        for done in pool.map(worker, range(told.seed, told.seed + jobs)):
            for seed, run in done:
                steps, runs = steps + run.steps, runs + 1
                if run.broke:
                    broken.append((seed, run))
                for fault, (index, words) in run.faults.items():
                    times, best = found.get(fault, (0, None))
                    found[fault] = (times + 1, min(filter(None, [best, (index, seed, words, run.trace)])))
        known = {(k["rule"], k["key"]) for k in json.loads(KNOWN.read_text())}
        fresh = {f: v for f, v in sorted(found.items()) if f not in known}

        def settle(numbered):
            number, (fault, (times, (index, seed, words, trace))) = numbered
            short = told.out / f"{told.layout}-{fault[0]}-{number}.bin"
            until = min(last, time.monotonic() + told.most)
            way = shrink(bombadil, driver(seed), fault, trace, short, until) if until - time.monotonic() > 5 else None
            shown = short.with_suffix(".png") if way is not None and picture(bombadil, short, short.with_suffix(".png")) else None
            return {"rule": fault[0], "key": fault[1], "words": words, "runs": times, "layout": told.layout, "seed": seed, "step": index, "trace": str(short if way is not None else trace), "actions": way, "picture": str(shown) if shown else None}

        easy = sorted(enumerate(fresh.items()), key=lambda f: (-f[1][1][0], f[1][1][1][0]))
        report = list(pool.map(settle, easy))
    for run in broken:
        report.insert(0, {"rule": "itStops", "key": next((line for line in run[1].broke.splitlines() if "#3 " in line or "rror" in line), "stopped"), "words": f"The run ended by itself.\n{run[1].broke}", "runs": 1, "layout": told.layout, "seed": run[0], "step": run[1].steps, "trace": str(run[1].trace), "actions": None, "picture": None})
    kept = {r["trace"] for r in report}
    for trace in told.out.glob(f"{told.layout}-[0-9]*.bin"):
        if str(trace) not in kept:
            trace.unlink()
    (told.out / f"{told.layout}.json").write_text(json.dumps(report, indent=1, ensure_ascii=False))
    for r in report:
        print(f"\n{r['rule']}: {r['words']}\n  {r['key']}\n  {r['runs']} of {runs} runs, {r['layout']}, seed {r['seed']}, step {r['step']}, {r['trace']}")
        for a in r["actions"] or []:
            print(f"    {json.dumps(a, ensure_ascii=False)}")
    print(f"\n{told.layout}: {steps} steps in {runs} runs and {told.minutes:g} minutes, {len(report)} new faults, {len(found) - len(fresh)} known ones met again.")
    sys.exit(1 if report else 0)


if __name__ == "__main__":
    main()
