#!/usr/bin/env bash
# Explicit stopped-world recovery backup. Never stops or starts a service.
set -euo pipefail
exec python3 "$(dirname "${BASH_SOURCE[0]}")/backup-prod.py" "$@"
