#!/usr/bin/env bash
# Shared helpers for the New Haven hot-reload dev loop. Sourced by the command
# scripts in this directory. See docs/hot-reload.md.
#
# Resolves the local JBR + HotswapAgent runtime installed by install-runtime.sh
# (marker at ${XDG_DATA_HOME:-~/.local/share}/new-haven/hot-reload/current-jbr-home)
# and the target mod directory under mods/<mod>.

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
LOCAL_JBR_MARKER="$DATA_HOME/new-haven/hot-reload/current-jbr-home"
HR_GRADLE_ARGS=()

# Resolve the hot-reload JBR: honor HOT_RELOAD_JAVA_HOME, else the install marker.
# Exports JAVA_HOME and fills HR_GRADLE_ARGS (empty if no JBR resolved — Gradle
# then falls back to its own toolchain, which won't support enhanced redefinition).
hr_setup_java() {
  if [[ -z "${HOT_RELOAD_JAVA_HOME:-}" && -f "$LOCAL_JBR_MARKER" ]]; then
    export HOT_RELOAD_JAVA_HOME="$(<"$LOCAL_JBR_MARKER")"
  fi
  if [[ -n "${HOT_RELOAD_JAVA_HOME:-}" ]]; then
    export JAVA_HOME="$HOT_RELOAD_JAVA_HOME"
    HR_GRADLE_ARGS=(
      "-Dorg.gradle.java.installations.paths=$HOT_RELOAD_JAVA_HOME"
      "-Dorg.gradle.java.installations.auto-detect=false"
    )
  fi
}

# Validate the <mod> arg and set MOD_DIR to mods/<mod>.
hr_mod_dir() {
  local mod="${1:-}"
  if [[ -z "$mod" ]]; then
    echo "usage: $(basename "${0}") <mod>   (e.g. newhaven-core, newhaven-followers, tempo)" >&2
    exit 2
  fi
  MOD_DIR="$REPO_ROOT/mods/$mod"
  if [[ ! -d "$MOD_DIR" ]]; then
    echo "hot-reload: no such mod 'mods/$mod'" >&2
    exit 2
  fi
}
