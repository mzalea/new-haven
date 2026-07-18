#!/usr/bin/env python3
"""Turn gallery notes + 🔬 marks into seed-taste signal.

Notes are the only place human taste enters the pipeline. Convention: start a
note with '+' (love) or '-' (nope); a 🔬 BlueMap mark counts as a strong '+'.
Free-text notes are fine too — the calibrate pass reads them as prose.

Two modes, sized to how many labels exist:

  --calibrate   (works from ~5 noted seeds) Build a prompt from the labeled
                maps (metrics + AI rating + your words) and pipe it through
                `claude -p` to produce archive/notes/seed-taste.md — a taste addendum
                future AI review batches must read — plus a list of seeds whose
                current ai_rating disagrees with your inferred taste.
                Set CLAUDE_BIN to override the CLI binary.

  --fit         (needs >= MIN_LABELS with both + and -) Fit a tiny logistic
                regression over the stored phase-2 metrics (the right-sized ML
                for tens of examples) and write taste_score 0-100 into
                seed-reviews.json for EVERY gated seed, so unreviewed shortlist
                seeds can be ranked by predicted taste. Model weights go to
                archive/preview-shots/worldgen-phase-1/live/taste-model.json.

Default (no flag): report label inventory and what's possible yet.
"""

import json
import math
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
LIVE = os.environ.get("LIVE_DIR", os.path.join(ROOT, "preview-shots", "worldgen-phase-1", "live"))
TASTE_MD = os.path.join(ROOT, "notes", "seed-taste.md")
MODEL_JSON = os.path.join(LIVE, "taste-model.json")
MIN_LABELS = 15
FEATURES = ["harbor_frac", "deep_frac", "natural_border", "voyage_islands",
            "ring_ocean_pct", "warm_ocean_share", "cold_ocean_share",
            "arctic_ocean_share", "biome_variety_1500", "land_top3_share"]


def load(path):
    if os.path.exists(path):
        try:
            return json.load(open(path))
        except (ValueError, OSError):
            pass
    return {}


def gather():
    """Return (labeled, reviews): labeled = [(seed, label, note)], label in
    {+1, -1, 0}; 0 = free-text note with no explicit sign (calibrate-only)."""
    fb = load(os.path.join(LIVE, "seed-feedback.json"))
    reviews = load(os.path.join(LIVE, "seed-reviews.json"))
    labeled = []
    for seed, e in fb.items():
        if not isinstance(e, dict) or seed not in reviews:
            continue
        note = (e.get("notes") or "").strip()
        bm = bool(e.get("bluemap"))
        if not note and not bm:
            continue
        if note.startswith("+") or bm:
            label = 1
        elif note.startswith("-"):
            label = -1
        else:
            label = 0
        labeled.append((seed, label, note))
    return labeled, reviews


def feature_vector(metrics):
    v = []
    for f in FEATURES:
        x = metrics.get(f)
        v.append(float(x) if x is not None else float("nan"))
    return v


def fit(labeled, reviews):
    rows = [(s, l) for s, l, _ in labeled if l != 0]
    pos = sum(1 for _, l in rows if l > 0)
    neg = len(rows) - pos
    if len(rows) < MIN_LABELS or pos < 3 or neg < 3:
        sys.exit(f"Not enough signed labels to fit ({len(rows)} total, {pos}+ / {neg}-; "
                 f"need >= {MIN_LABELS} with >= 3 of each). Keep noting maps with +/-, "
                 f"or use --calibrate (works from ~5).")

    X, y = [], []
    for seed, label in rows:
        X.append(feature_vector(reviews[seed].get("metrics", {})))
        y.append(1.0 if label > 0 else 0.0)

    # Standardize; impute NaN with column mean.
    n, d = len(X), len(FEATURES)
    mean, std = [0.0] * d, [1.0] * d
    for j in range(d):
        col = [X[i][j] for i in range(n) if not math.isnan(X[i][j])]
        mean[j] = sum(col) / len(col) if col else 0.0
        var = sum((c - mean[j]) ** 2 for c in col) / len(col) if col else 1.0
        std[j] = math.sqrt(var) or 1.0
        for i in range(n):
            X[i][j] = 0.0 if math.isnan(X[i][j]) else (X[i][j] - mean[j]) / std[j]

    # Logistic regression, gradient descent, L2 — deliberately tiny.
    w, b, lr, l2 = [0.0] * d, 0.0, 0.1, 0.1
    for _ in range(2000):
        gw, gb = [l2 * wj for wj in w], 0.0
        for i in range(n):
            z = b + sum(w[j] * X[i][j] for j in range(d))
            p = 1.0 / (1.0 + math.exp(-max(-30, min(30, z))))
            e = p - y[i]
            gb += e
            for j in range(d):
                gw[j] += e * X[i][j]
        b -= lr * gb / n
        for j in range(d):
            w[j] -= lr * gw[j] / n

    def score(metrics):
        v = feature_vector(metrics)
        z = b + sum(w[j] * ((0.0 if math.isnan(v[j]) else (v[j] - mean[j]) / std[j]))
                    for j in range(d))
        return round(100.0 / (1.0 + math.exp(-max(-30, min(30, z)))), 1)

    for seed, r in reviews.items():
        if r.get("metrics"):
            r["taste_score"] = score(r["metrics"])
    tmp = os.path.join(LIVE, "seed-reviews.json.tmp")
    with open(tmp, "w") as f:
        json.dump(reviews, f, indent=2)
    os.replace(tmp, os.path.join(LIVE, "seed-reviews.json"))
    with open(MODEL_JSON, "w") as f:
        json.dump({"features": FEATURES, "weights": w, "bias": b,
                   "mean": mean, "std": std, "n_labels": n}, f, indent=2)

    ranked = sorted(((r["taste_score"], s) for s, r in reviews.items()
                     if r.get("phase2") == "pass" and r.get("ai_rating") is None
                     and "taste_score" in r), reverse=True)
    print(f"Fitted on {n} labels ({pos}+ / {neg}-); taste_score written for all gated seeds.")
    print(f"Feature pull (standardized weights): "
          + ", ".join(f"{f}={w[j]:+.2f}" for j, f in enumerate(FEATURES)))
    print("\nUnreviewed shortlist, predicted-taste first (next AI batch order):")
    for t, s in ranked[:15]:
        print(f"  {t:>5}  {s}")


def calibrate(labeled, reviews):
    if len(labeled) < 5:
        sys.exit(f"Only {len(labeled)} noted/marked seeds — leave a few more notes "
                 f"(+/- prefixes help) or 🔬 marks first, then rerun.")
    lines = []
    for seed, label, note in labeled:
        r = reviews[seed]
        tag = {1: "LIKED", -1: "DISLIKED", 0: "NOTE"}[label]
        lines.append(f"- seed {seed} [{tag}] ai_rating={r.get('ai_rating')} "
                     f"metrics={json.dumps(r.get('metrics', {}))}\n  user note: {note or '(bluemap mark only)'}")
    rubric = open(os.path.join(HERE, "REVIEW-PIPELINE.md")).read()
    prompt = f"""You are calibrating the AI seed reviewer for the New Haven Minecraft pack.
The runbook below defines the scoring rubric and review voice. The user has left
notes / marks on specific seed maps; from these, infer their TASTE — what they
consistently value or dislike beyond (or against) the rubric.

Write a markdown taste addendum with exactly these sections:
# Seed taste addendum (generated by tune-taste.py --calibrate)
## Inferred preferences   — bullet list, each grounded in the cited seeds
## Rubric nudges          — concrete adjustments to how the four geometry
                            components should be weighed for THIS user
## Re-review              — seeds whose current ai_rating likely conflicts
                            with the inferred taste (seed, why, direction)
Be specific and cite seeds. Do not restate the rubric.

--- RUNBOOK ---
{rubric}
--- LABELED SEEDS ---
{chr(10).join(lines)}
"""
    claude = os.environ.get("CLAUDE_BIN", "claude")
    print(f"Asking {claude} to infer taste from {len(labeled)} labeled seeds…")
    res = subprocess.run([claude, "-p", prompt], capture_output=True, text=True, timeout=600)
    if res.returncode != 0 or not res.stdout.strip():
        sys.exit(f"claude CLI failed: {res.stderr.strip() or 'empty output'}")
    os.makedirs(os.path.dirname(TASTE_MD), exist_ok=True)
    with open(TASTE_MD, "w") as f:
        f.write(res.stdout)
    print(f"Wrote {TASTE_MD} — future AI review batches read this before rating.")
    print("\n" + res.stdout)


def main():
    labeled, reviews = gather()
    if "--fit" in sys.argv:
        fit(labeled, reviews)
    elif "--calibrate" in sys.argv:
        calibrate(labeled, reviews)
    else:
        pos = sum(1 for _, l, _ in labeled if l > 0)
        neg = sum(1 for _, l, _ in labeled if l < 0)
        free = sum(1 for _, l, _ in labeled if l == 0)
        print(f"Label inventory: {pos} liked (+/🔬), {neg} disliked (-), {free} free-text notes.")
        print(f"--calibrate needs ~5 (have {len(labeled)}); "
              f"--fit needs {MIN_LABELS} signed with 3+ each way (have {pos + neg}).")


if __name__ == "__main__":
    main()
