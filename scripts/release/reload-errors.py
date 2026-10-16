#!/usr/bin/env python3
"""Reject new reload errors and errors naming changed namespaced resources."""
import argparse
import json
from pathlib import Path
import re
import sys

ERROR = re.compile(r"Couldn't (?:parse|load|read)|Failed to (?:load|parse|reload)|Error while loading|Parsing error|failed to reload|\bERROR\b|Exception", re.I)
ID = re.compile(r'(?<![a-z0-9_.-])([a-z0-9_.-]+:[a-z0-9_./-]+)')


def normalize(line):
    return re.sub(r'^.*?\]:\s*', '', line).strip()


def resource_ids(changes):
    result = set()
    for path in changes.splitlines():
        parts = path.split('/')
        if len(parts) >= 5 and parts[1] == 'data':
            # Accept full IDs and registry-qualified diagnostic spellings.
            offset = 5 if parts[3] == 'tags' else 4
            result.add(parts[2]+':'+ '/'.join(parts[offset:]).removesuffix('.json'))
            result.add(parts[2]+':'+ '/'.join(parts[3:]).removesuffix('.json'))
    return result


def failures(text, changes, baseline):
    changed = resource_ids(changes)
    known = set(baseline)
    rejected = []
    for line in text.splitlines():
        if not ERROR.search(line): continue
        message = normalize(line)
        ids = {value.removesuffix('.json') for value in ID.findall(message)}
        # Generic errors are never waived. Recorded errors require resource IDs,
        # exact messages, and disjointness from the complete changed resource set.
        if not ids or ids & changed or message not in known:
            rejected.append(line)
    return rejected


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--changes', required=True)
    parser.add_argument('--baseline', type=Path)
    args = parser.parse_args()
    baseline = json.loads(args.baseline.read_text()) if args.baseline else []
    print('\n'.join(failures(sys.stdin.read(), args.changes, baseline)))
