"""Fixed remote boolean-only observation; never tests production Issues writes."""


def consumer_preflight(root):
    # Self-contained for streaming through the existing trusted SSH observer.
    import json
    import stat
    import subprocess
    import urllib.request
    import urllib.error
    from pathlib import Path

    result = dict(container_observed=False, running=False, token_observed=False,
                  token_present=False, wiring_matches=False, mounts_match=False,
                  env_private=False, state_private=False, metadata_attempted=False,
                  metadata_read_ok=False, authentication_rejected=False,
                  metadata_request_failed=False, issues_write_tested=False,
                  production_transport_tested=False)
    def private(path, directory=False):
        try:
            if any(parent.is_symlink() for parent in path.parents):
                return False
            info = path.lstat()
            return bool(not path.is_symlink() and
                        (stat.S_ISDIR(info.st_mode) if directory else stat.S_ISREG(info.st_mode))
                        and not info.st_mode & 0o077)
        except OSError:
            return False
    root = Path(root)
    result['env_private'] = private(root/'server/discord-bot/.env')
    result['state_private'] = private(root/'server/discord-bot/state', True)
    try:
        reply = subprocess.run(['docker', 'inspect', '--type', 'container', 'new-haven-discord-bot'],
                               capture_output=True, text=True, timeout=15, check=True)
        records = json.loads(reply.stdout)
        if len(records) != 1 or records[0].get('Name') != '/new-haven-discord-bot':
            return result
        record = records[0]
        entries = record['Config']['Env']
        if not isinstance(entries, list) or not all(isinstance(item, str) and '=' in item for item in entries):
            return result
        env = {}
        for item in entries:
            key, value = item.split('=', 1)
            if key in env:
                return result
            env[key] = value
        result['container_observed'] = True
        result['running'] = record.get('State', {}).get('Running') is True
        result['token_observed'] = True
        token = env.get('GITHUB_TOKEN', '')
        result['token_present'] = bool(token.strip())
        expected = dict(GITHUB_REPO='mzalea/new-haven', EVENTS_OUTBOX='/mcdata/events.jsonl',
                        CONSOLE_PIPE='/mcdata/.console.in', SQLITE_PATH='/state/bot.sqlite')
        result['wiring_matches'] = all(env.get(key) == value for key, value in expected.items())
        mounts = record.get('Mounts', [])
        result['mounts_match'] = all(sum(m.get('Destination') == dest and m.get('Source') == str(source)
                                                   and m.get('RW') is True for m in mounts) == 1
            for dest, source in [('/mcdata', root/'server/data'), ('/state', root/'server/discord-bot/state')])
        if not result['token_present']:
            return result
        class NoRedirect(urllib.request.HTTPRedirectHandler):
            def redirect_request(self, req, fp, code, msg, headers, newurl):
                return None
        request = urllib.request.Request('https://api.github.com/repos/mzalea/new-haven',
            headers={'Authorization': 'Bearer '+token, 'Accept': 'application/vnd.github+json',
                     'User-Agent': 'new-haven-readonly-consumer-preflight'})
        result['metadata_attempted'] = True
        try:
            with urllib.request.build_opener(NoRedirect).open(request, timeout=5) as response:
                result['metadata_read_ok'] = response.status == 200
                result['metadata_request_failed'] = response.status != 200
        except urllib.error.HTTPError as error:
            result['authentication_rejected'] = error.code == 401
            result['metadata_request_failed'] = True
        except (OSError, ValueError):
            result['metadata_request_failed'] = True
    except (OSError, ValueError, KeyError, TypeError, subprocess.SubprocessError):
        # Never include exception text, command output, env values or response body.
        pass
    return result
