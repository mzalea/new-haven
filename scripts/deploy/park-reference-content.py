#!/usr/bin/env python3
"""Park retired quest/guide inputs during a stopped-server handoff.

Moves only definitions, the guide datapack, and retired mod jars out of load
paths. Player inventories, quest progress, teams, and firsts history stay put.
The caller must have stopped Minecraft before invoking this migration.
"""

import argparse
from pathlib import Path
import re
import tempfile


RETIRED_JAR = re.compile(
    r"(?:ftb[-_]?quests|ftb[-_]?library|ftb[-_]?teams)(?:-(?:neoforge-|forge-)?[0-9][^/]*)?\.jar"
    r"|patchouli(?:-[0-9][^/]*)?\.jar"
    r"|plasmovoice(?:-[a-z]+)?(?:-[0-9][^/]*)?\.jar",
    re.IGNORECASE,
)


def require_real_path(root: Path, path: Path) -> None:
    for part in (path, *path.parents):
        if part == root:
            break
        if part.is_symlink():
            raise ValueError(f"refusing symlinked runtime path: {part}")


def park(data_dir: Path) -> Path | None:
    if data_dir.is_symlink() or not data_dir.is_dir():
        raise ValueError("data directory must be an existing real directory")
    root = data_dir.resolve()
    targets = [
        root / "config/ftbquests/quests",
        root / "world/datapacks/newhaven_field_guide",
    ]
    mods = root / "mods"
    require_real_path(root, mods)
    if mods.exists():
        targets.extend(p for p in sorted(mods.iterdir()) if RETIRED_JAR.fullmatch(p.name))
    archive_root = root / ".newhaven-parked/reference-content"
    # Validate every path before moving anything, including a previous archive root.
    for path in [archive_root, *targets]:
        require_real_path(root, path)
    targets = [path for path in targets if path.exists()]
    if not targets:
        print("quests/guide: no retired runtime inputs to park")
        return None
    archive_root.mkdir(parents=True, exist_ok=True)
    archive = Path(tempfile.mkdtemp(prefix="handoff-", dir=archive_root))
    for path in targets:
        destination = archive / path.relative_to(root)
        destination.parent.mkdir(parents=True, exist_ok=True)
        path.rename(destination)
        print(f"quests/guide: parked {path.relative_to(root)} -> {destination}")
    return archive


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("data_dir", type=Path)
    park(parser.parse_args().data_dir)
