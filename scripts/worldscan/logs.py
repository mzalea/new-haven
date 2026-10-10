"""List every block in #minecraft:logs by reading tag files out of the jars.

usage: logs.py <out.json> <jar or dir> [<jar or dir> ...]

Tags merge across jars the way the game merges them (a file with
"replace": true discards entries from jars read before it). Datapack folders
are accepted too. Nested jars (jar-in-jar) are read one level deep.
"""
import glob
import io
import json
import os
import sys
import zipfile
from collections import defaultdict

PREFIX = 'data/'
MID = '/tags/block/'
NETHER = ('crimson_', 'warped_')


def tag_files(zf):
    for n in zf.namelist():
        if n.startswith(PREFIX) and MID in n and n.endswith('.json'):
            ns, rest = n[len(PREFIX):].split(MID, 1)
            yield ns + ':' + rest[:-5], n


def read_zip(zf, source, tags, skipped):
    for tag, name in tag_files(zf):
        try:
            doc = json.loads(zf.read(name))
        except (json.JSONDecodeError, UnicodeDecodeError) as e:
            skipped.append('%s!%s: %s' % (source, name, e)); continue
        if doc.get('replace'): tags[tag] = []
        for v in doc.get('values', []):
            if isinstance(v, dict): v = v.get('id')
            if v: tags[tag].append((v, source))
    for n in zf.namelist():
        if n.endswith('.jar') and n.startswith('META-INF/'):
            try:
                read_zip(zipfile.ZipFile(io.BytesIO(zf.read(n))), source + '!' + os.path.basename(n), tags, skipped)
            except zipfile.BadZipFile as e:
                skipped.append('%s!%s: %s' % (source, n, e))


def resolve(tag, tags, seen):
    out = {}
    if tag in seen: return out
    seen.add(tag)
    for v, src in tags.get(tag, []):
        if v.startswith('#'): out.update(resolve(v[1:], tags, seen))
        else: out.setdefault(v, src)
    return out


if __name__ == '__main__':
    if len(sys.argv) < 3: sys.exit(__doc__)
    jars = []
    for a in sys.argv[2:]:
        jars += sorted(glob.glob(os.path.join(a, '*.jar'))) if os.path.isdir(a) else [a]
    tags, skipped = defaultdict(list), []
    for j in jars:
        if os.path.getsize(j) == 0: skipped.append(j + ': empty file (mount placeholder)'); continue
        try:
            read_zip(zipfile.ZipFile(j), os.path.basename(j), tags, skipped)
        except zipfile.BadZipFile as e:
            skipped.append('%s: %s' % (j, e))
    logs = resolve('minecraft:logs', tags, set())
    rows = [dict(id=k, source=v, nether=k.split(':')[1].startswith(NETHER)) for k, v in sorted(logs.items())]
    json.dump(dict(logs=rows, skipped=skipped), open(sys.argv[1], 'w'), indent=1)
    print(len(rows), 'blocks in #minecraft:logs;', len(skipped), 'inputs skipped')
    for s in skipped: print('  skipped', s)
