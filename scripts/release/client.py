"""Prepare indexed game files once; production publishes these same bytes."""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import tarfile
import tomllib

from bundle import extract
from plan import fingerprint, inventory
from evidence import compatibility


def inputs(root):
    files=inventory(root)
    selected={p:h for p,h in files.items() if p.startswith('client/') and not p.startswith(('client/modpack/','client/modpack-beta/')) or p.startswith(('scripts/release/client.py','scripts/gen-client-pack.sh','scripts/sync-smallships-client-config.py','scripts/verify-map-compat.py','scripts/ci/'))}
    compose=(root/'server/beta/compose.yml').read_text()
    pins=re.search(r'(?ms)^\s+MODRINTH_PROJECTS:\s*\|\n(.*?)(?=^\s{0,6}\S|\Z)',compose)
    if not pins: raise ValueError('Missing pinned Modrinth projects')
    selected['modrinth']=pins[1]
    selected['version']=(root/'pack/version.toml').read_text()
    selected['smallships']=(root/'server/config-overrides/smallships-common.toml').read_text()
    selected['loader']={key:re.search(rf'^\s+{key}:\s*(.+)$',compose,re.M)[1] for key in ('VERSION','NEOFORGE_VERSION')}
    mods=tomllib.loads((root/'mods/manifest.toml').read_text())['mods']
    for name,entry in mods.items():
        if entry['client']:
            jar=root/f'mods/{name}/build/libs/{entry["jar"]}'
            selected[str(jar.relative_to(root))]=hashlib.sha256(jar.read_bytes()).hexdigest()
    selected.update({p:h for p,h in files.items() if p.startswith('mods-vendored/')})
    return fingerprint(selected)


def tree_hash(path):
    return fingerprint({str(p.relative_to(path)):hashlib.sha256(p.read_bytes()).hexdigest() for p in sorted(path.rglob('*')) if p.is_file() and p.name not in ('status.json',)})


def pair(root, client_hash):
    files=inventory(root)
    compose=(root/'server/beta/compose.yml').read_text()
    image=re.search(r'^\s+image:\s*(\S+)',compose,re.M)[1]
    loader={key:re.search(rf'^\s+{key}:\s*(.+)$',compose,re.M)[1] for key in ('VERSION','NEOFORGE_VERSION')}
    mods=tomllib.loads((root/'mods/manifest.toml').read_text())['mods']
    server={p:h for p,h in files.items() if p.startswith(('mods-vendored/','server/config-overrides/'))}
    server['modrinth']=re.search(r'(?ms)^\s+MODRINTH_PROJECTS:\s*\|\n(.*?)(?=^\s{0,6}\S|\Z)',compose)[1]
    for name,entry in mods.items():
        if entry['deploy_beta']:
            jar=root/f'mods/{name}/build/libs/{entry["jar"]}'
            server[str(jar.relative_to(root))]=hashlib.sha256(jar.read_bytes()).hexdigest()
    verifier=fingerprint({p:h for p,h in files.items() if p.startswith(('scripts/ci/cljoin','scripts/ci/client-join-smoke.sh','scripts/verify-client-pack.py'))})
    return compatibility(fingerprint(server),client_hash,loader,image,verifier)


def prepare(root):
    output=root/'.release/client'; evidence=root/'.release/client-evidence.json'
    desired=inputs(root)
    baseline=os.environ.get('NH_BASELINE_ARCHIVE')
    if output.exists(): shutil.rmtree(output)
    if baseline:
        try:
            with tempfile.TemporaryDirectory(prefix='nh-client-baseline-') as directory:
                old=Path(directory)/'source'; manifest=extract(Path(baseline),old)
                if manifest['run_id'] != os.environ.get('NH_BASELINE_RUN_ID'): raise ValueError('Wrong baseline run')
                record=json.loads((old/'.release/client-evidence.json').read_text())
                if record['input_sha256']==desired and tree_hash(old/'.release/client')==record['payload_sha256']:
                    shutil.copytree(old/'.release/client',output)
        except (OSError,ValueError,KeyError,tarfile.TarError) as error: print(f'Client baseline unavailable: {error}')
    if not output.exists():
        pack=Path(os.environ.get('PACK_REPO','/srv/new-haven/pack'))/'beta'
        if not (pack/'pack.toml').is_file(): raise ValueError('Client seed missing: provision service-owned PACK_REPO/beta before main delivery')
        output.mkdir(parents=True)
        subprocess.run(['rsync','-a','--exclude=.git/','--exclude=handoff/','--exclude=beta/','--exclude=status.json','--exclude=New-Haven.zip',str(pack)+'/',str(output)+'/'],check=True)
        env=dict(os.environ,PACK=str(output),PACKWIZ=os.environ.get('PACKWIZ_BIN',os.environ.get('PACKWIZ','packwiz')))
        subprocess.run(['bash','scripts/gen-client-pack.sh','--channel','beta'],cwd=root,env=env,check=True)
    version=tomllib.loads((root/'pack/version.toml').read_text())['version']
    packfile=output/'pack.toml'
    packfile.write_text(re.sub(r'(?m)^version\s*=.*$', 'version = '+json.dumps(version),packfile.read_text(),count=1))
    payload=tree_hash(output)
    evidence.write_text(json.dumps(dict(schema=1,input_sha256=desired,payload_sha256=payload,compatibility_key=pair(root,payload)),indent=2)+'\n')
