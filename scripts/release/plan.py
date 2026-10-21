#!/usr/bin/env python3
"""Read-only release planning against a complete target inventory, never a push diff."""
import argparse
import hashlib
import json
import io
import tarfile
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[2]
NONSHIPPING = ('docs/', 'apps/pipeline-dashboard/', '.agents/')
DATA = re.compile(r'^pack/datapacks/([^/]+)/data/([^/]+)/(recipes?|loot_tables?|tags/items?|tags/blocks?|predicates?|advancements?)/(.+)\.json$')


def hash_bytes(value):
    return hashlib.sha256(value).hexdigest()


def fingerprint(files):
    return hash_bytes(json.dumps(files, sort_keys=True, separators=(',', ':')).encode())


def inventory(root=ROOT, ref=None):
    if ref:
        data = subprocess.check_output(['git', 'archive', ref], cwd=root)
        with tarfile.open(fileobj=io.BytesIO(data)) as archive:
            return {m.name: hash_bytes(archive.extractfile(m).read()) for m in archive if m.isfile()}
    if (root/'release.json').is_file():
        record = json.loads((root/'release.json').read_text())
        return {p:h for p,h in record['files'].items() if not p.startswith('.release/') and ('/build/' not in p or p.startswith('mods/newhaven-trees/build/'))}
    names = subprocess.check_output(['git', 'ls-files', '-z'], cwd=root).decode().split('\0')[:-1]
    return {name: hash_bytes(read(root, name)) for name in names}



def read(root, name, ref=None):
    return subprocess.check_output(['git', 'show', f'{ref}:{name}'], cwd=root) if ref else (root/name).read_bytes()


def nonshipping(path):
    return path.startswith(NONSHIPPING) or '/' not in path and path.endswith(('.md', '.txt')) or path in ('.gitignore', '.github/ISSUE_TEMPLATE/config.yml')


def component(path):
    if nonshipping(path): return 'documentation'
    if path.startswith('server/discord-bot/'): return 'bot'
    if path.startswith(('client/', 'pack/client-', 'pack/version.toml')): return 'client'
    if path.startswith('pack/datapacks/'): return 'data'
    return 'runtime'


def configured(root, ref=None, channel="prod"):
    # Match literal entries only. New registrations always require manual delivery.
    text = read(root, 'server/beta/compose.yml' if channel == 'beta' else 'server/compose.yml', ref).decode()
    content = '\n'.join(line.split('#', 1)[0] for line in text.splitlines())
    return set(re.findall(r'/datapacks-src/([^/\s:"]+)', content))


def eligible(path, old, new, packs, baseline_files):
    parts = path.split('/')
    if len(parts) < 4 or parts[2] not in packs:
        return False
    prefix = '/'.join(parts[:3])+'/'
    if not any(p.startswith(prefix) for p in baseline_files): return False
    if path.endswith('/pack.mcmeta'):
        if old is None or new is None: return False
        try:
            a, b = json.loads(old), json.loads(new)
            a['pack'].pop('description', None); b['pack'].pop('description', None)
            return a == b
        except (ValueError, KeyError, TypeError): return False
    match = DATA.fullmatch(path)
    if not match: return False
    if path in baseline_files and old is None: return False
    try:
        for content in (old, new):
            if content is None: continue
            value = json.loads(content)
            if not isinstance(value, dict): return False
            if match[3] in ('advancement', 'advancements') and 'rewards' in value: return False
    except (ValueError, TypeError): return False
    return True


def classify(candidate, baseline, content, packs, target="prod"):
    changed = sorted(p for p in candidate.keys() | baseline.keys() if candidate.get(p) != baseline.get(p))
    shipping = [p for p in changed if not nonshipping(p) and not (target == 'beta' and component(p) == 'bot')]
    kinds = {component(p) for p in shipping}
    reasons = []
    if not shipping:
        action = 'bot-manual' if target == 'beta' and any(component(p) == 'bot' for p in changed) else 'checks-only'
    elif kinds == {'data'} and all(eligible(p, *content(p), packs, baseline) for p in shipping):
        action = 'reload'; reasons.append('Only declarative data in existing configured packs changed')
    elif kinds == {'client'}: action = 'client-manual'
    elif kinds == {'bot'}: action = 'bot-manual'
    else:
        action = 'restart-manual'
        reasons.append('Runtime, control, unknown, mixed, or non-reloadable changes require review')
    apps = [app for app in ('apps/pipeline-dashboard', 'server/discord-bot') if any(p.startswith(app+'/') for p in changed)]
    if any(p.startswith(('scripts/', '.github/')) or p == 'mise.toml' for p in changed):
        apps = ['apps/pipeline-dashboard', 'server/discord-bot']
    return dict(schema=1, action=action, automatic=action == 'reload', changed=changed,
                shipping=shipping, checks=['repository', *apps], reasons=reasons,
                baseline=fingerprint(baseline), candidate=fingerprint(candidate))


def preview(root, baseline_ref=None, receipt=None, target='beta'):
    current = inventory(root)
    if baseline_ref:
        baseline = inventory(root, baseline_ref)
        content = lambda p: (read(root, p, baseline_ref) if p in baseline else None, read(root, p) if p in current else None)
        packs = configured(root, baseline_ref, target) & configured(root, channel=target)
        result = classify(current, baseline, content, packs, target)
        result['baseline_kind'] = 'git-replay'
    elif receipt:
        record = json.loads(receipt.read_text())
        baseline = record['files']
        # Runtime receipts retain relevant metadata bytes to evaluate description-only edits.
        old_metadata = record.get('metadata', {})
        def content(p):
            old = old_metadata.get(p)
            return (old.encode() if old is not None else None, read(root, p) if p in current else None)
        result = classify(current, baseline, content, set(record['configured_packs']) & configured(root, channel=target), target)
        result['baseline_kind'] = 'recorded-runtime; observation required before mutation'
    else:
        result = dict(schema=1, action='blocked', automatic=False, changed=[], shipping=[], checks=['repository'],
                      reasons=['No target runtime receipt. Bootstrap and observe the target before delivery.'])
    result['target'] = target
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--target', choices=['beta', 'prod'], required=True)
    parser.add_argument('--base', help='Historical replay only; never authorizes deployment')
    parser.add_argument('--receipt', type=Path)
    args = parser.parse_args()
    receipt = args.receipt or Path('/srv/new-haven')/args.target/'.newhaven-runtime.json'
    print(json.dumps(preview(ROOT, args.base, receipt if receipt.exists() else None, args.target), indent=2))
