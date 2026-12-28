#!/usr/bin/env python3
"""Fails when the last load test broke a limit. Usage: check_results.py [results.csv]"""
import csv
import math
import sys
from collections import defaultdict

MAX_P95_MS = 200
MIN_REQUESTS = 100  # for each step, so a run that barely started cannot pass

path = sys.argv[1] if len(sys.argv) > 1 else "target/jmeter/results/checkout.csv"
times, errors = defaultdict(list), defaultdict(int)
with open(path, newline="") as f:
    for row in csv.DictReader(f):
        times[row["label"]].append(int(row["elapsed"]))
        errors[row["label"]] += row["success"] != "true"

steps = ["Browse", "Search", "Place order", "Pay", "View order"]
problems = [f"{n} failed requests in {label}" for label, n in errors.items() if n]
print(f"{'Step':<14}{'Requests':>10}{'Errors':>8}{'p95 ms':>8}")
for step in steps:
    ordered = sorted(times[step])
    p95 = ordered[math.ceil(len(ordered) * 0.95) - 1] if ordered else 0
    print(f"{step:<14}{len(ordered):>10}{errors[step]:>8}{p95:>8}")
    if len(ordered) < MIN_REQUESTS:
        problems.append(f"{step} ran only {len(ordered)} times")
    if p95 > MAX_P95_MS:
        problems.append(f"{step} p95 is {p95} ms, over the {MAX_P95_MS} ms limit")

print("\n".join(["", "FAILED"] + problems) if problems else "\nWithin limits")
sys.exit(bool(problems))
