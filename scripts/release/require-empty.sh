#!/usr/bin/env bash
# A one-shot promotion condition, independent of automatic delivery opt-in.
set -euo pipefail
[[ "${NH_REQUIRE_EMPTY:-0}" == 1 ]] || exit 0
: "${PROD_HOST:?}" "${PROD_USER:?}" "${NH_SSH_KEY:?}" "${NH_KNOWN_HOSTS:?}"
[[ $PROD_HOST =~ ^[A-Za-z0-9.-]+$ && $PROD_USER =~ ^[a-z_][a-z0-9_-]*$ ]] || exit 1
SSH=(ssh -F /dev/null -i "$NH_SSH_KEY" -o BatchMode=yes -o IdentitiesOnly=yes
  -o StrictHostKeyChecking=yes -o "UserKnownHostsFile=$NH_KNOWN_HOSTS" "$PROD_USER@$PROD_HOST")
if [[ "${NH_HANDOFF_SERVER_STOPPED:-0}" == 1 ]]; then
  running="$("${SSH[@]}" 'docker inspect -f "{{.State.Running}}" new-haven')"
  [[ "$running" == false ]] || { echo 'Expected stopped handoff server is running or unverified; publication aborted.' >&2; exit 1; }
  echo 'Production confirmed stopped; no players can be connected.'
  exit 0
fi
response="$("${SSH[@]}" 'docker exec new-haven rcon-cli list')"
if ! grep -Eq '^There are 0 of a max(imum)? of [0-9]+ players online:' <<<"$response"; then
  echo 'Production is occupied or the player count is unverified; conditional promotion aborted.' >&2
  exit 1
fi
printf '%s\n' 'Production confirmed empty.'
