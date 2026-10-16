#!/usr/bin/env bash
# Administrative setup only. Does not register or start Actions runners.
set -euo pipefail
[[ $EUID == 0 ]] || { echo 'Run through pkexec or sudo as administrator.' >&2; exit 1; }
[[ $# == 0 || ( $# == 1 && $1 == --developer-docker ) ]] || exit 2
getent group docker >/dev/null
if ! id newhaven >/dev/null 2>&1; then
  useradd --system --create-home --home-dir /var/lib/new-haven --shell /bin/bash newhaven
fi
usermod -aG docker newhaven
if [[ ${1:-} == --developer-docker ]]; then
  usermod -aG docker michael
fi
install -d -o newhaven -g newhaven -m 0750 /var/lib/new-haven /var/lib/new-haven/runners /srv/new-haven
install -d -o newhaven -g newhaven -m 0700 /var/lib/new-haven/.ssh /etc/new-haven
systemctl enable --now docker.service
printf 'Host prepared; runners remain offline. Re-login after Docker group changes.\n'
