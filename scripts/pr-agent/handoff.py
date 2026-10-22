#!/usr/bin/env python3
"""Signal evidence completion using the GITHUB_TOKEN dispatch exception, not a model."""
import json
import os
from pathlib import Path
import subprocess
import time

from controller import BOT, GitHub, run_id
from core import sha


def main():
    api = GitHub(os.environ['GITHUB_REPOSITORY'])
    if os.environ['GITHUB_EVENT_NAME'] != 'workflow_dispatch' or os.environ['GITHUB_REF_NAME'] != api.default_branch():
        raise ValueError('Handoff must originate from trusted default-branch test dispatch')
    event = json.loads(Path(os.environ['GITHUB_EVENT_PATH']).read_text())
    if event['sender']['login'] != BOT:
        api.authorized(event['sender']['login'])
    inputs = event['inputs']
    number = int(inputs['pr'])
    identifier = run_id(os.environ['GITHUB_RUN_ID'])
    # The handoff is only a signal; the controller independently validates the
    # actual workflow ID/event/ref, final conclusion, artifact and full identity.
    _, state = api.previous(number)
    if (not state or state.get('head') != sha(inputs['head']) or state.get('base') != sha(inputs['base'])
            or state.get('ticket') != inputs['ticket'] or not api.current(state)):
        print('Superseded test dispatch; no completion signal')
        return
    payload = {'ref': api.default_branch(), 'inputs': {'pr': str(number), 'evidence_run_id': str(identifier)}}
    # A lost response can create duplicates; consumption is idempotent per run ID.
    for attempt in range(3):
        try:
            api.api('actions/workflows/pr-agent.yml/dispatches', 'POST', payload)
            return
        except subprocess.CalledProcessError:
            if attempt == 2:
                raise
            time.sleep(1)


if __name__ == '__main__':
    main()
