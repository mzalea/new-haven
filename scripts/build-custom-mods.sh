#!/usr/bin/env bash
# Build the pack's custom mod jars so server/compose.yml can bind-mount them.
#
# compose.yml mounts each mod's build/libs/<mod>-0.1.0.jar into /data/mods.
# Docker turns a missing bind-mount source into an empty directory, which itzg
# then skips (or chokes on) — so the jars must exist before `docker compose up`.
# Run this first, or after changing any custom-mod source.
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
mods=(gooddog hearthfolk tempo foodeffects sleepatdusk)
version="0.1.0"

fail=0
for mod in "${mods[@]}"; do
  dir="$repo_root/$mod"
  jar="$dir/build/libs/$mod-$version.jar"
  echo "==> building $mod"
  (cd "$dir" && ./gradlew jar -q)
  if [[ -f "$jar" ]]; then
    echo "    ok: $jar"
  else
    echo "    MISSING after build: $jar" >&2
    fail=1
  fi
done

if [[ $fail -ne 0 ]]; then
  echo "one or more custom-mod jars did not build" >&2
  exit 1
fi
echo "all ${#mods[@]} custom-mod jars present"
