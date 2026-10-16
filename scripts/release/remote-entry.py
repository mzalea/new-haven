#!/usr/bin/env python3
"""Runs from a verified temporary release on the target, never the working tree."""
import argparse
import json
import sys
from pathlib import Path

from bundle import ROOT
from runtime import receipt, observed, write_atomic

parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('action',choices=['observe','record','reload','bot'])
parser.add_argument('--root',type=Path,required=True)
parser.add_argument('--target',choices=['beta','prod'],required=True)
parser.add_argument('--automatic',action='store_true')
parser.add_argument('--proof',action='store_true')
args=parser.parse_args()
path=args.root/'.newhaven-runtime.json'
if args.action=='observe':
    if path.exists():
        record=json.loads(path.read_text());observed(args.root,record);print(json.dumps(record))
    else: print('null')
elif args.action=='record':
    manifest=json.loads((ROOT/'release.json').read_text())
    proof=json.load(sys.stdin) if args.proof else None
    record=receipt(ROOT,args.root,manifest,args.target,proof)
    if proof:
        record.update(client_input_sha256=proof['client_input_sha256'],client_publication=proof['client_publication'],pack_sha256=proof['pack_sha256'])
    write_atomic(path,record)
elif args.action=='bot':
    import os,subprocess
    subprocess.run(['bash',str(ROOT/'scripts/release/bot.sh')],env=dict(os.environ,NH_PROD_ROOT=str(args.root),NH_SOURCE_REPO=str(ROOT)),check=True)
else:
    import importlib.util
    spec=importlib.util.spec_from_file_location('reload_transaction',ROOT/'scripts/release/reload.py')
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    module.apply(args.root,args.target,args.automatic)
