"""Required exact join + tracked config invariance; never Microsoft-auth testing."""
import hashlib
import json
from pathlib import Path

from acceptance_runtime import probe, validate_observation
from evidence import proof_matches
from plan import fingerprint

ID = 'client.compatibility-invariants'
ASSERTIONS = ['required-exact-client-join', 'live-online-mode', 'tracked-auth-config-invariant']


def auth_path(path):
    return path == 'server/compose.yml' or path.startswith(('server/config-overrides/', 'client/config/'))


def validate_evidence(evidence, current, inputs):
    fields = {'kind', 'source_sha', 'main_run', 'release_sha256', 'compatibility_key', 'pack_sha256',
              'client_join', 'auth_config_files', 'microsoft_auth_tested', 'runtime'}
    if (not isinstance(evidence, dict) or set(evidence) != fields
            or evidence['kind'] != 'client-compatibility-invariants'
            or any(evidence[k] != current[k] for k in ('source_sha', 'main_run', 'release_sha256', 'compatibility_key', 'pack_sha256'))
            or evidence['client_join'] != 'passed' or evidence['microsoft_auth_tested'] is not False
            or not current['auth_config_files'] or 'server/compose.yml' not in current['auth_config_files']
            or evidence['auth_config_files'] != current['auth_config_files']):
        raise ValueError('Missing exact client join/tracked authentication invariance evidence')
    validate_observation(evidence['runtime'], current, inputs)


def execute(source, current, beta, spec):
    source, beta = Path(source), Path(beta)
    manifest = json.loads((source/'release.json').read_text())
    actual = {p:hashlib.sha256((source/p).read_bytes()).hexdigest() for p in manifest['files'] if auth_path(p)}
    if actual != current['auth_config_files']:
        raise ValueError('Tracked authentication config changed; explicit uncovered scope remains')
    receipt = json.loads((beta/'.newhaven-runtime.json').read_text())
    proof = receipt.get('compatibility', {})
    if (fingerprint(receipt) != current['beta_receipt_sha256'] or not proof_matches(proof, current['compatibility_key'])
            or any(proof.get(k) != current[k] for k in ('source_sha', 'pack_sha256'))
            or proof.get('release_sha256') != current['release_sha256'] or str(proof.get('run_id')) != current['main_run']):
        raise ValueError('Required exact client join proof differs')
    evidence = dict(kind='client-compatibility-invariants',
        **{k:current[k] for k in ('source_sha', 'main_run', 'release_sha256', 'compatibility_key', 'pack_sha256')},
        client_join=proof['client_join'], auth_config_files=actual, microsoft_auth_tested=False,
        runtime=probe(source, beta, current['release_sha256']))
    validate_evidence(evidence, current, spec['inputs'])
    return dict(id=ID,status='passed',assertions=ASSERTIONS,inputs=spec['inputs'],
                implementation_sha256=spec['implementation_sha256'],cleanup='passed',evidence=evidence)
