#!/usr/bin/env python3

from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
from typing import Any


DEFAULT_BLOCKS_PATH = Path.home() / ".local" / "state" / "new-haven" / "pipeline-blocks.json"


def load_block(stage: str, path: Path) -> dict[str, Any] | None:
    if not path.exists():
        return None
    try:
        payload = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise RuntimeError(f"cannot read pipeline block state: {exc}") from exc
    blocks = payload.get("blocks") if isinstance(payload, dict) else None
    if not isinstance(blocks, dict):
        raise RuntimeError("pipeline block state has no blocks object")
    entry = blocks.get(stage)
    return entry if isinstance(entry, dict) else None


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Fail when a local New Haven pipeline stage is blocked")
    parser.add_argument("stage")
    parser.add_argument("--state-file", default=os.environ.get("NH_PIPELINE_BLOCKS", str(DEFAULT_BLOCKS_PATH)))
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    try:
        block = load_block(args.stage, Path(args.state_file).expanduser())
    except RuntimeError as exc:
        print(f"::error::{exc}")
        return 1
    if block and block.get("blocked"):
        reason = str(block.get("reason") or "blocked from the local New Haven dashboard")
        print(f"::error::Pipeline stage '{args.stage}' is manually blocked: {reason}")
        return 1
    print(f"Pipeline stage '{args.stage}' is not blocked")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
