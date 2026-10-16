#!/usr/bin/env bash
set -euo pipefail
# Called only inside client-server-handoff.sh after exact client staging.
bash scripts/deploy/beta-deploy.sh prepare
if [[ "${NH_CLIENT_UNCHANGED:-0}" != "1" ]]; then bash scripts/promote-client-pack.sh beta; fi
NH_CLIENT_PUBLICATION_VERIFIED=1 bash scripts/deploy/beta-deploy.sh activate
