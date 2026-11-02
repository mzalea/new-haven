#!/bin/sh
# This file comes from the trusted controller checkout, never from the PR.
set -eu
python /control/verify_tools.py
# Each test gets fresh bounded RAM-backed storage; source and image caches stay read-only.
cp -R /source/. /work/
mkdir -p "$HOME"
if [ ! -f "$HOME/.nh-cache-ready" ]; then
  if [ -d /opt/nh-cache ]; then cp -R /opt/nh-cache/. "$HOME/"; fi
  touch "$HOME/.nh-cache-ready"
fi
# The owner-provisioned image has pinned mise tools on PATH and cached dependency
# downloads/wheels. Network is disabled, and missing dependencies fail closed.
export MISE_TRUSTED_CONFIG_PATHS=/work
if [ ! -x /work/.dev/venv/bin/python ]; then
  python -m venv /work/.dev/venv
fi
/work/.dev/venv/bin/python -m pip install --no-index --find-links=/opt/wheels -r /work/scripts/dev/requirements.txt
exec "$@"
