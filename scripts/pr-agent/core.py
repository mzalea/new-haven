"""Pure policy for bounded PR repair, test selection and exact-head readiness."""
import base64
import json
from pathlib import PurePosixPath
import re
import tomllib

MARKER = '<!-- new-haven-pr-agent:v1 -->'
MAX_PASSES = 2
MAX_CONTEXT = 240_000
PROTECTED = ('.github/', '.git', '.codex', '.agents', 'AGENTS.md', 'mise.toml',
             'systemd/', 'mods/manifest.toml', 'server/compose.yml',
             'server/beta/', 'server/config-overrides/', 'client/', 'pack/version.toml')
# Trusted controller owns pack-version conflict resolution. Changes to shipping settings
# and automation require an operator, not inferred model authorization.


def sha(value):
    if not isinstance(value, str) or not re.fullmatch('[0-9a-f]{40}', value):
        raise ValueError('Expected full commit SHA')
    return value


def editable(path):
    p = PurePosixPath(path)
    return (isinstance(path, str) and path == str(p) and not p.is_absolute()
            and '..' not in p.parts and not any(part.startswith('.') for part in p.parts)
            and not any(path == x or path.startswith(x if x.endswith('/') else x + '/')
                        for x in PROTECTED)
            and path.startswith(('mods/', 'pack/datapacks/', 'apps/', 'server/discord-bot/', 'scripts/tests/')))


def catalog(manifest):
    tests = {'repository': {'argv': ['python', 'scripts/dev/workflow.py', 'check-repository'], 'seconds': 300},
             'pack-version': {'argv': ['python', '/control/pack_version.py'], 'seconds': 30}}
    for app in ('apps/pipeline-dashboard', 'server/discord-bot'):
        tests[app] = {'argv': ['python', '/control/app_checks.py', app], 'seconds': 600}
    for name, entry in manifest.items():
        if not re.fullmatch('[a-z][a-z0-9-]*', name):
            raise ValueError('Invalid manifest mod name')
        if entry['ci'] or entry['prebuilt']:
            tests['mod:' + name] = {'argv': ['python', 'scripts/dev/workflow.py', 'mod-check', name], 'seconds': 120 if entry['prebuilt'] else 480}
    return tests


def selection(paths, manifest, requested=()):
    known = catalog(manifest)
    required = {'repository', 'pack-version'}
    for path in paths:
        if path.startswith('mods/gooddog/'):
            required.update(('mod:gooddog', 'mod:newhaven-core'))
        for name in manifest:
            if path.startswith('mods/' + name + '/'):
                required.add('mod:' + name)
        for app in ('apps/pipeline-dashboard', 'server/discord-bot'):
            if path.startswith(app + '/'):
                required.add(app)
    # Shared/runtime/control/unknown inputs conservatively exercise all active mods/apps.
    if any(not p.startswith(('docs/', 'README', 'LICENSE', 'mods/', 'pack/datapacks/',
                              'apps/pipeline-dashboard/', 'server/discord-bot/')) for p in paths):
        required.update(known)
    unknown = set(requested) - known.keys()
    if unknown:
        raise ValueError('Unknown test IDs: ' + ', '.join(sorted(unknown)))
    required.update(requested)
    # Stable dependency order, even if model requests Core without Good Dog.
    if 'mod:newhaven-core' in required:
        required.add('mod:gooddog')
    if sum(known[test]['seconds'] for test in required) > 4800:
        raise ValueError('Mandatory checks exceed the reviewed 80-minute budget; split the catalog explicitly')
    return sorted(required, key=lambda x: ({'repository': 0, 'pack-version': 1, 'mod:gooddog': 2}.get(x, 3), x))



def human_required(paths):
    return any((p.startswith('mods/') and '/src/main/' in p) or
               (p.startswith('mods/') and p.endswith('.jar')) or
               p.startswith(('mods-vendored/', 'pack/worldgen/', 'pack/datapacks/', 'client/', 'server/config-overrides/')) or
               p in ('server/compose.yml', 'server/beta/compose.yml') for p in paths)


def validate_result(result, manifest):
    keys = {'summary', 'fixes', 'blockers', 'decisions', 'tests', 'human_cases', 'patch'}
    if not isinstance(result, dict) or set(result) != keys:
        raise ValueError('Malformed model result')
    for key in ('summary', 'patch'):
        if not isinstance(result[key], str):
            raise ValueError('Invalid ' + key)
    for key in ('fixes', 'blockers', 'decisions', 'tests', 'human_cases'):
        if not isinstance(result[key], list) or len(result[key]) > 12 or any(
                not isinstance(v, str) or len(v) > 2000 for v in result[key]):
            raise ValueError('Invalid ' + key)
    if (len(json.dumps(result)) > MAX_CONTEXT or
            len(json.dumps({k:v for k,v in result.items() if k != 'patch'})) > 12000 or
            len(result['human_cases']) > 5):
        raise ValueError('Oversized model result')
    selection([], manifest, result['tests'])
    return result


def exact_evidence(evidence, state, control_sha, run_id, *, require_success=True):
    if not isinstance(evidence, dict):
        return False
    if any(evidence.get(k) != state.get(k) for k in ('pr', 'head', 'base', 'ticket', 'tests', 'image')):
        return False
    if evidence.get('control') != control_sha or str(evidence.get('run_id')) != str(run_id):
        return False
    results = evidence.get('results', [])
    return (isinstance(results, list) and all(isinstance(r, dict) for r in results)
            and len(results) == len(state['tests']) and [r.get('id') for r in results] == state['tests']
            and all(type(r.get('exit')) is int and (not require_success or r['exit'] == 0) for r in results)
            and evidence.get('complete') is True)


def status(state, tests_passed=False):
    if state.get('error'):
        return 'automated-blocked'
    result = state.get('result', {})
    if result.get('blockers') or result.get('decisions'):
        return 'automated-blocked'
    if not tests_passed:
        return 'working'
    if result.get('human_cases'):
        return 'human-pending'
    return 'ready-for-review'  # Never merge or production authority.


def encode_state(state):
    return '<!-- nh-state:' + base64.b64encode(json.dumps(state, separators=(',', ':')).encode()).decode() + ' -->'


def decode_state(body):
    match = re.search(r'<!-- nh-state:([A-Za-z0-9+/=]+) -->', body)
    if not body.startswith(MARKER) or not match or len(match[1]) > 60_000:
        return None
    try:
        state = json.loads(base64.b64decode(match[1], validate=True))
        sha(state['head']); sha(state['base'])
        if type(state['pr']) is not int or not 0 <= state['passes'] <= MAX_PASSES:
            return None
        return state
    except (ValueError, KeyError, TypeError):
        return None


def render(state):
    result = state.get('result', {})
    lines = [MARKER, f"**New Haven agent: {state['status']}**", '',
             f"PR head `{state['head']}` · base `{state['base']}` · repair pass {state['passes']}/{MAX_PASSES}",
             '', result.get('summary', 'Preparing review and deterministic checks.')]
    for title, key in [('Applied fixes', 'fixes'), ('Code blockers', 'blockers'),
                       ('Michael’s decisions', 'decisions'), ('Human acceptance request', 'human_cases')]:
        if result.get(key):
            lines += ['', f'**{title}**'] + ['- ' + x for x in result[key]]
    if state.get('error'):
        lines += ['', '**Automation blocker**', state['error']]
    lines += ['', '**Reviewed test IDs**', ', '.join(state.get('tests', [])) or 'Pending']
    if state.get('evidence_url'):
        lines += ['', f"[Exact-head test evidence]({state['evidence_url']})"]
    lines += ['', '**Runlog**'] + ['- ' + x for x in state.get('log', [])[-12:]]
    lines += ['', 'Human cases are requests, not recorded passes. After beta is available, acceptance must name the '
              'immutable release/run/hash, client and beta identities, tester, time, steps and expected/actual outcomes. '
              'PR readiness neither merges code nor approves production.', '', encode_state(state)]
    body = '\n'.join(lines)
    if len(body) > 60_000:
        raise ValueError('Report exceeds GitHub comment limit')
    return body


def pack_conflict(ours, theirs):
    a, b = tomllib.loads(ours), tomllib.loads(theirs)
    av, bv = a.pop('version'), b.pop('version')
    am, bm = re.fullmatch(r'(.+\.)(\d+)', av), re.fullmatch(r'(.+\.)(\d+)', bv)
    if a != b or not am or not bm or am[1] != bm[1]:
        raise ValueError('Pack conflict requires a design decision')
    version = am[1] + str(max(int(am[2]), int(bm[2]) + 1))
    return re.sub(r'(?m)^version\s*=.*$', 'version = ' + json.dumps(version), theirs)
