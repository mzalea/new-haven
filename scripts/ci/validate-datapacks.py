#!/usr/bin/env python3
"""CI datapack validation gate (New Haven CI/CD spike §6, Phase 0).

Read-only structural check the CI runner can perform without a Minecraft server:
every JSON file under `pack/datapacks/**` parses, and every datapack that ships a
`pack.mcmeta` has a valid one (parses + has the `pack.pack_format` field).

This does NOT run the `build_*.py` generators — those regenerate tracked output
and would mutate the tree. Regenerating is a source-authoring step, not a CI gate.
The one true verifier in the tree (mods/newhaven-trees/verify.py) is run
separately by the workflow.

Exit 0 = all files parse; non-zero (with a listed reason) on the first batch of
failures. Run from the repo root: python3 scripts/ci/validate-datapacks.py
"""
import json
import os
import re
import sys

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
PACKS_DIR = os.path.join(REPO_ROOT, "pack", "datapacks")

# A Minecraft resource location: an optional `#` tag prefix, an optional
# `namespace:` (lowercase [a-z0-9_.-]), then a `path` (adds `/`). No spaces, no
# uppercase. This is what an ingredient `item`/`tag` value must be — it catches
# corruption like the rewrite's `c:crsource notes` (space + truncated id), which
# is valid JSON but a nonsense id the game would silently drop.
RESOURCE_LOCATION = re.compile(r"^#?([a-z0-9_.-]+:)?[a-z0-9_.-/]+$")

errors = []
json_count = 0
mcmeta_count = 0


def check_resource_locations(data, relpath):
    """Every `item`/`tag` string value must be a well-formed resource location."""
    if isinstance(data, dict):
        for key, value in data.items():
            if key in ("item", "tag") and isinstance(value, str):
                if not RESOURCE_LOCATION.match(value):
                    errors.append(
                        f"{relpath}: malformed {key} resource location — {value!r}"
                    )
            else:
                check_resource_locations(value, relpath)
    elif isinstance(data, list):
        for item in data:
            check_resource_locations(item, relpath)


def check_json(path):
    global json_count
    json_count += 1
    try:
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
    except Exception as e:  # noqa: BLE001 — CI wants the reason, any parse error is fatal
        errors.append(f"{os.path.relpath(path, REPO_ROOT)}: invalid JSON — {e}")
        return

    check_resource_locations(data, os.path.relpath(path, REPO_ROOT))

    if f"{os.sep}tags{os.sep}" in path and isinstance(data, dict):
        if "remove" in data and "values" not in data:
            errors.append(
                f"{os.path.relpath(path, REPO_ROOT)}: tag removal requires a values list"
            )


def check_mcmeta(path):
    global mcmeta_count
    mcmeta_count += 1
    try:
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
    except Exception as e:  # noqa: BLE001
        errors.append(f"{os.path.relpath(path, REPO_ROOT)}: invalid pack.mcmeta — {e}")
        return
    if "pack" not in data or "pack_format" not in data.get("pack", {}):
        errors.append(
            f"{os.path.relpath(path, REPO_ROOT)}: pack.mcmeta missing pack.pack_format"
        )


def main():
    if not os.path.isdir(PACKS_DIR):
        print(f"FAIL: no datapack dir at {PACKS_DIR}", file=sys.stderr)
        return 1

    for root, _dirs, files in os.walk(PACKS_DIR):
        for name in files:
            path = os.path.join(root, name)
            if name == "pack.mcmeta":
                check_mcmeta(path)
            elif name.endswith(".json"):
                check_json(path)

    print(f"checked {json_count} JSON file(s), {mcmeta_count} pack.mcmeta file(s)")
    if errors:
        print(f"\nFAIL: {len(errors)} problem(s):", file=sys.stderr)
        for e in errors:
            print(f"  - {e}", file=sys.stderr)
        return 1
    print("OK: all datapack files valid")
    return 0


if __name__ == "__main__":
    sys.exit(main())
