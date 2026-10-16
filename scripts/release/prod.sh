#!/usr/bin/env bash
set -euo pipefail
: "${PROD_HOST:?}" "${PROD_USER:?}" "${PROD_ROOT:?}" "${NH_SSH_KEY:?}" "${NH_KNOWN_HOSTS:?}"
[[ $PROD_HOST =~ ^[A-Za-z0-9.-]+$ && $PROD_USER =~ ^[a-z_][a-z0-9_-]*$ && $PROD_ROOT =~ ^/[A-Za-z0-9/_-]+$ ]] \
  || { echo 'Unsafe production coordinates' >&2; exit 1; }
export NH_PROD_ROOT="$PROD_ROOT"
SSH=(ssh -F /dev/null -i "$NH_SSH_KEY" -o BatchMode=yes -o IdentitiesOnly=yes -o StrictHostKeyChecking=yes -o "UserKnownHostsFile=$NH_KNOWN_HOSTS")
REMOTE="$PROD_USER@$PROD_HOST"
remote() { "${SSH[@]}" "$REMOTE" "$@"; }
# Build argv safely; rsync accepts the transport as one string.
printf -v TRANSPORT '%q ' "${SSH[@]}"
export NH_SSH_TRANSPORT="$TRANSPORT"
python3 scripts/check-pipeline-block.py deploy-prod
# All of these are read-only. No snapshot or stopped-world backup is taken here.
remote "test -f '$PROD_ROOT/server/.env' && test -f '$PROD_ROOT/server/discord-bot/.env' && test -f '$PROD_ROOT/server/discord-bot/state/bot.sqlite'"
remote "NH_PROD_ROOT='$PROD_ROOT' bash '$PROD_ROOT/scripts/deploy/backup-prod.sh' plan"
# Require an existing verified recovery archive; never create one during promotion.
remote "cd '$PROD_ROOT' && python3 -c 'import importlib.util,pathlib; s=importlib.util.spec_from_file_location(\"backup\",\"scripts/deploy/backup-prod.py\"); m=importlib.util.module_from_spec(s); s.loader.exec_module(m); p=pathlib.Path(\"backups/latest\"); a=p.resolve() if p.is_symlink() else pathlib.Path(p.read_text().strip()); a=a if a.is_absolute() else pathlib.Path(\"backups\")/a; m.validate_archive(a); print(\"Existing recovery archive verified\")'"
bash scripts/release/require-empty.sh
# Publish immutable target first. The handoff holds the channel lock through health.
bash scripts/client-server-handoff.sh prod bash scripts/release/prod-handoff.sh
