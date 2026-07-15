#!/usr/bin/env bash
# Assemble demo/data/mods: the confirmed-core pack jars + the two freshly-built
# custom jars. Re-run any time after rebuilding gooddog/hearthfolk to refresh.
#
# The pack jars (server/data/mods) are git-ignored artifacts that live in the
# main checkout. Override PACK_MODS if yours are elsewhere.
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$here/.." && pwd)"

PACK_MODS="${PACK_MODS:-$repo/server/data/mods}"
GOODDOG_JAR="${GOODDOG_JAR:-$repo/gooddog/build/libs/gooddog-0.1.0.jar}"
HEARTHFOLK_JAR="${HEARTHFOLK_JAR:-$repo/hearthfolk/build/libs/hearthfolk-0.1.0.jar}"

dest="$here/data/mods"

if [[ ! -d "$PACK_MODS" ]]; then
  echo "ERROR: pack mods dir not found: $PACK_MODS" >&2
  echo "Set PACK_MODS to the confirmed-core mods directory (server/data/mods)." >&2
  exit 1
fi
for jar in "$GOODDOG_JAR" "$HEARTHFOLK_JAR"; do
  if [[ ! -f "$jar" ]]; then
    echo "ERROR: custom jar not built: $jar" >&2
    echo "Build it first, e.g.  (cd gooddog && ./gradlew assemble)" >&2
    exit 1
  fi
done

rm -rf "$dest"
mkdir -p "$dest"

# Pack companion set (Dynamic Trees, Farmer's Delight, Aquaculture, Serene
# Seasons + TerraBlender/GlitchCore, Better Days, and the rest of confirmed-core).
cp "$PACK_MODS"/*.jar "$dest/"
pack_n=$(ls "$dest"/*.jar | wc -l)

# Fresh custom jars (overwrite any copy that came from the pack dir).
cp -f "$GOODDOG_JAR" "$dest/gooddog.jar"
cp -f "$HEARTHFOLK_JAR" "$dest/hearthfolk.jar"

echo "Assembled $(ls "$dest"/*.jar | wc -l) jars into $dest"
echo "  pack jars: $pack_n   + gooddog.jar + hearthfolk.jar (fresh)"
