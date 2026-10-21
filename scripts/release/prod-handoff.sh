#!/usr/bin/env bash
set -euo pipefail
SSH=(ssh -F /dev/null -i "$NH_SSH_KEY" -o BatchMode=yes -o IdentitiesOnly=yes -o StrictHostKeyChecking=yes -o "UserKnownHostsFile=$NH_KNOWN_HOSTS")
REMOTE="$PROD_USER@$PROD_HOST"
remote() { "${SSH[@]}" "$REMOTE" "$@"; }
# Reuse proven stopping/recovery scripts already installed on production; do not
# replace any live runtime or deploy code before its rollback capture.
if remote "test -f '$PROD_ROOT/server/data/.newhaven-handoff-failure.json'"; then
  remote "NH_PROD_ROOT='$PROD_ROOT' bash -s -- verify" < scripts/release/snapshot-runtime.sh
else
  remote "NH_PROD_ROOT='$PROD_ROOT' bash -s -- snapshot" < scripts/release/snapshot-runtime.sh
  remote "NH_PROD_ROOT='$PROD_ROOT' bash -s -- verify" < scripts/release/snapshot-runtime.sh
fi
printf -v DEPLOY_ENV 'NH_CLIENT_STAGED_VERIFIED=1 NH_CLIENT_PUBLICATION_VERIFIED=1 NH_PROD_ROOT=%q NH_SOURCE_SHA=%q NH_SOURCE_TREE_SHA=%q NH_SOURCE_KIND=github NH_SOURCE_DIRTY=false NH_VERSION=%q NH_WORKFLOW_RUN_ID=%q NH_WORKFLOW_URL=%q NH_CLIENT_UPDATE=%q NH_REQUIRE_EMPTY=%q' \
  "$PROD_ROOT" "$NH_SOURCE_SHA" "$NH_SOURCE_TREE_SHA" "$NH_VERSION" "$NH_WORKFLOW_RUN_ID" "$NH_WORKFLOW_URL" "${NH_CLIENT_UPDATE:-1}" "${NH_REQUIRE_EMPTY:-0}"
PREPARE_ROOT="${NH_REMOTE_RELEASE_SOURCE:-$PROD_ROOT}"
[[ "$PREPARE_ROOT" =~ ^/[A-Za-z0-9/_.-]+$ ]] || exit 1
remote "$DEPLOY_ENV bash '$PREPARE_ROOT/scripts/deploy/prod-deploy.sh' prepare"
export NH_HANDOFF_SERVER_STOPPED=1
# Every writer below runs in the stopped window. Persistent data, credentials,
# bot source/state and recovery archives are outside the sync allowlist.
# Archive mtimes are normalized: compare content even when file sizes match.
for tree in mods-vendored pack/datapacks pack/worldgen server/config-overrides; do
  rsync -azc --delete --mkpath -e "$NH_SSH_TRANSPORT" "$tree/" "$REMOTE:$PROD_ROOT/$tree/"
done
mapfile -t mods < <(python3 scripts/ci/mod-manifest.py list deploy_prod)
for mod in "${mods[@]}"; do
  rsync -azc --mkpath -e "$NH_SSH_TRANSPORT" "mods/$mod/build/libs/" "$REMOTE:$PROD_ROOT/mods/$mod/build/libs/"
done
rsync -azc --mkpath -e "$NH_SSH_TRANSPORT" scripts/deploy/ "$REMOTE:$PROD_ROOT/scripts/deploy/"
rsync -azc --mkpath -e "$NH_SSH_TRANSPORT" server/server-icon.png "$REMOTE:$PROD_ROOT/server/server-icon.png"
rsync -azc -e "$NH_SSH_TRANSPORT" server/compose.yml "$REMOTE:$PROD_ROOT/server/compose.yml.next"
remote "cd '$PROD_ROOT/server' && docker compose -f compose.yml.next config >/dev/null && mv compose.yml.next compose.yml"
if [[ "${NH_BOT_UNCHANGED:-0}" != "1" ]]; then
rsync -azc --delete --mkpath --exclude='.env' --exclude='*.env' --exclude='state/' --exclude='node_modules/' \
  -e "$NH_SSH_TRANSPORT" server/discord-bot/ "$REMOTE:$PROD_ROOT/server/discord-bot/"
fi
if [[ "${NH_CLIENT_UNCHANGED:-0}" != "1" ]]; then bash scripts/promote-client-pack.sh prod; fi
remote "$DEPLOY_ENV bash '$PROD_ROOT/scripts/deploy/prod-deploy.sh' activate"

if [[ "${NH_BOT_UNCHANGED:-0}" != "1" ]]; then
remote "cd '$PROD_ROOT/server' && docker compose build discord-bot && docker compose up -d --no-build --no-deps discord-bot"
fi
