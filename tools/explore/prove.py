#!/usr/bin/env python3
import os
import re
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from hunt import HERE, HUNT, explore

PHONE = {"thePhoneShowsAPointer", "backDoesNotLeadOut", "backLosesThePlace", "tooSmallToTap"}


def main():
    bombadil = os.environ["BOMBADIL"]
    rules = re.findall(r"^export const (\w+) = never\(", HUNT.read_text(), re.M)
    jobs = [(layout, seed, "", 15) for layout in ("desktop", "phone") for seed in (1, 2)]
    jobs += [("phone" if rule in PHONE else "desktop", 1, rule, 20) for rule in rules]
    bad = 0

    with tempfile.TemporaryDirectory() as folder, ThreadPoolExecutor(int(os.environ.get("EXPLORE_JOBS", "4"))) as pool:

        def play(job):
            layout, seed, fault, seconds = job
            trace = Path(folder) / f"{layout}-{seed}-{fault}.bin"
            spec = Path(folder) / f"{fault}.ts"
            spec.write_text(f'export {{ {fault}, aPerson }} from "{HUNT}";\n')
            for seed in range(seed, seed + (3 if fault else 1)):
                run = explore(bombadil, [sys.executable, str(HERE / "stand.py"), layout, str(seed), *([fault] if fault else [])], trace, seconds, *((spec, "--exit-on-violation") if fault else ()))
                trace.unlink(missing_ok=True)
                if run.broke or run.faults and fault in {rule for rule, _ in run.faults}:
                    break
            return run

        for (layout, seed, fault, _), run in zip(jobs, pool.map(play, jobs)):
            hit = {rule for rule, _ in run.faults}
            right = not run.broke and (fault in hit if fault else not hit)
            bad += not right
            print(f"{'ok  ' if right else 'FAIL'} {layout} {'broken: ' + fault if fault else f'good, seed {seed}'}, {run.steps} steps", flush=True)
            if not right:
                print(run.broke or "\n".join(f"     {r} | {k} | step {i}: {w}" for (r, k), (i, w) in run.faults.items()))
    sys.exit(1 if bad else 0)


main()
