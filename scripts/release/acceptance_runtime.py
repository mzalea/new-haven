"""Exact reviewed read-only beta runtime execution, not consumer/player evidence."""
from pathlib import Path
import re

from beta_feedback_probe import probe

ID = 'beta-feedback-runtime'
ASSERTIONS = ['exact-worker-context', 'matching-live-beta', 'shared-fifo-reader', 'matching-owner', 'private-state']
BUILD = ('Dockerfile', 'package.json', 'package-lock.json', 'tsconfig.json', 'tsconfig.build.json')


def runtime_inputs(inputs):
    return {p: sha for p, sha in inputs.items() if p.startswith('server/discord-bot/src/')
            or p in ['server/discord-bot/'+name for name in BUILD] or p == 'server/beta/compose.feedback.yml'}


def validate_observation(observation, current, inputs):
    fields = {'contract', 'assertions', 'source_sha', 'main_run', 'archive_sha256', 'beta_generation',
              'beta_receipt_sha256', 'beta_receipt_bytes_sha256', 'inputs', 'fifo', 'private_state_mode',
              'consumer_started', 'credentials_read'}
    if (not isinstance(observation, dict) or set(observation) != fields or observation['contract'] != ID
            or observation['assertions'] != ASSERTIONS
            or observation['source_sha'] != current['source_sha'] or observation['main_run'] != current['main_run']
            or observation['archive_sha256'] != current['release_sha256']
            or observation['beta_generation'] != current['beta_generation']
            or observation['beta_receipt_sha256'] != current['beta_receipt_sha256']
            or not isinstance(observation['beta_receipt_bytes_sha256'], str)
            or not re.fullmatch('[a-f0-9]{64}', observation['beta_receipt_bytes_sha256'])
            or observation['inputs'] != runtime_inputs(inputs) or observation['private_state_mode'] != '0700'
            or observation['consumer_started'] is not False or observation['credentials_read'] is not False):
        raise ValueError('Runtime observation differs from exact candidate/inputs')
    fifo = observation['fifo']
    if (not isinstance(fifo, dict) or set(fifo) != {'reader_present', 'bytes_written', 'uid', 'gid'}
            or fifo['reader_present'] is not True or type(fifo['bytes_written']) is not int or fifo['bytes_written'] != 0
            or any(type(fifo[k]) is not int or fifo[k] <= 0 for k in ('uid', 'gid'))):
        raise ValueError('Missing actual read-only FIFO/owner observation')


def execute(source, current, beta, spec):
    observation = probe(Path(source), Path(beta), current['release_sha256'])
    validate_observation(observation, current, spec['inputs'])
    return dict(id=ID, status='passed', assertions=observation['assertions'], inputs=spec['inputs'],
                implementation_sha256=spec['implementation_sha256'], cleanup='passed', evidence=observation)
