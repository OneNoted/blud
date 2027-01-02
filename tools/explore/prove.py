#!/usr/bin/env python3
import argparse
import os
import re
import shlex
import shutil
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from hunt import HERE, HUNT, explore

PHONE = {"thePhoneShowsAPointer", "backDoesNotLeadOut", "backLosesThePlace", "tooSmallToTap"}


def main():
    bombadil = os.environ["BOMBADIL"]
    rules = re.findall(r"^export const (\w+) = never\(", HUNT.read_text(), re.M)
    parser = argparse.ArgumentParser(prog="tools/explore/run.sh prove")
    parser.add_argument("layout", nargs="?", choices=["desktop", "phone"])
    parser.add_argument("seed", nargs="?", type=int)
    parser.add_argument("case", nargs="?", default="good", choices=["good", *rules])
    parser.add_argument("--reproduce", type=Path)
    args = parser.parse_args()
    if (args.layout and args.seed is None) or (args.reproduce and not args.layout):
        parser.error("give a layout and seed together")
    if args.layout:
        jobs = [(args.layout, args.seed, args.case)]
    else:
        jobs = [(layout, seed, "good") for layout in ("desktop", "phone") for seed in (1, 2)]
        jobs += [("phone" if rule in PHONE else "desktop", 1, rule) for rule in rules]
    bad = 0

    with tempfile.TemporaryDirectory() as folder, ThreadPoolExecutor(int(os.environ.get("EXPLORE_JOBS", "4"))) as pool:

        def play(job):
            layout, seed, case = job
            trace = Path(folder) / f"{layout}-{seed}-{case}.bin"
            spec = trace.with_suffix(".ts")
            good = case == "good"
            checks = ", ".join(rules) if good else case
            spec.write_text(f'export {{ {checks} }} from "{HUNT}";\nexport {{ walk }} from "{HUNT.with_name("prove.ts")}";\n')
            driver = [sys.executable, str(HERE / "stand.py"), layout, str(seed)]
            if not good:
                driver.append(case)
            replay = ["--reproduce", args.reproduce] if args.reproduce else []
            seconds = 15 if good else 20
            return explore(bombadil, driver, trace, None if replay else seconds, spec, "--exit-on-violation", *replay)

        for (layout, seed, case), run in zip(jobs, pool.map(play, jobs)):
            hit = {rule for rule, _ in run.faults}
            right = not run.broke and (not hit if case == "good" else case in hit)
            bad += not right
            name = "good" if case == "good" else f"broken: {case}"
            print(f"{'ok  ' if right else 'FAIL'} {layout} {name}, seed {seed}, {run.steps} steps", flush=True)
            if not right:
                if run.broke:
                    print(run.broke)
                elif case != "good":
                    print(f"     {case} missed its defect.")
                for (rule, key), (step, words) in run.faults.items():
                    print(f"     {rule} | {key} | step {step}: {words}")
                command = ["tools/explore/run.sh", "prove", layout, str(seed), case]
                if args.reproduce:
                    command.extend(["--reproduce", str(args.reproduce)])
                elif run.trace.is_file() and run.steps:
                    out = Path(os.environ.get("EXPLORE_OUT", "dist/explore")) / "prove"
                    out.mkdir(parents=True, exist_ok=True)
                    saved = out / run.trace.name
                    shutil.copyfile(run.trace, saved)
                    command.extend(["--reproduce", str(saved)])
                print("Run again:", shlex.join(command), flush=True)
    sys.exit(1 if bad else 0)


main()
