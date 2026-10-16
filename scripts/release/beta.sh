#!/usr/bin/env bash
set -euo pipefail
# Called only inside client-server-handoff.sh after exact client staging.
bash scripts/deploy/beta-deploy.sh prepare
bash scripts/promote-client-pack.sh beta
NH_CLIENT_PUBLICATION_VERIFIED=1 bash scripts/deploy/beta-deploy.sh activate
