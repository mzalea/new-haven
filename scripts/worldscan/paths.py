"""Where things live on this machine. Every value can be overridden by an environment variable."""
import glob
import os

HOME = os.path.expanduser('~')
# a checkout that has the built mod jars and server/data/mods (worktrees usually do not)
REPO = os.environ.get('NH_REPO', HOME + '/projects/new-haven')
# the local copy of the world: region/ plus the scanner's outputs and the books
WORLD = os.environ.get('NH_WORLD_COPY', HOME + '/backups/new-haven-prod/full-region-2026-09-29')
# a server data dir with every Modrinth mod downloaded (the join smoke keeps one)
MOD_CACHE = os.environ.get('NH_MOD_CACHE', HOME + '/.cache/nh-cljoin/server-data')
PACK_SRC = os.environ.get('NH_TREEPACK', REPO + '/mods/newhaven-trees/src')
CLIENT_JAR = os.environ.get('NH_CLIENT_JAR', HOME + '/.gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar')
# the treepack folder of the checkout these scripts sit in (jocode.py, src/, trials/)
TREEPACK_DIR = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'mods', 'newhaven-trees'))


def dt_jar():
    # the vendored fork jar prod and beta run, then a downloaded stock jar
    for pattern in (REPO + '/mods-vendored/dynamictrees-neoforge-*.jar', REPO + '/server/data/mods/dynamictrees-neoforge-*.jar',
                    MOD_CACHE + '/mods/dynamictrees-neoforge-*.jar'):
        hits = sorted(glob.glob(pattern))
        if hits: return hits[-1]
    raise FileNotFoundError('no Dynamic Trees jar under %s or %s' % (REPO, MOD_CACHE))


def asset_jars():
    """Jars that hold textures and models: the vanilla client, then every mod."""
    jars = [CLIENT_JAR, dt_jar()] + sorted(glob.glob(MOD_CACHE + '/mods/*.jar')) + sorted(glob.glob(REPO + '/mods-vendored/*.jar'))
    return [j for j in jars if os.path.isfile(j) and os.path.getsize(j)]
