import json, os, glob, re
SL="SL/data/still_life/worldgen"
OUT="/home/michael/projects/new-haven/pack/datapacks/zz_newhaven_dt_trees/data/still_life/worldgen"
def read(p):
    try: return json.load(open(p))
    except: return None
TREE_MAP={
 "oak":1,"oak_large":1,"oak_ancient":1,"oak_old":1,"oak_old_large":1,"mopane":1,"teak":1,
 "birch":1,"birch_large":1,"birch_dead":1,"spruce":1,"spruce_large":1,"spruce_small":1,"douglas_fir":1,"douglas_fir_large":1,
 "willow":1,"willow_dead":1,"acacia":1,"acacia_large":1,"mahogany":1,"mahogany_large":1,"kapok":1,"kapok_small":1,"red_mangrove":1,
 "cypress":1,"pine":1,"larch":1,"cedar":1,"olive":1,"olive_large":1,"beech":1,"beech_large":1,"dead_tree":1,"fir":1,"linden":1,
 "white_mangrove":1,"black_pine":1,"marula":1,"marula_old":1,"baobab":1,"baobab_large":1,
}
def maps(base):  # does this SL tree map to a DT species we plant?
    if base in TREE_MAP: return True
    for suf in ("_sparse","_noise","_common","_additional","_large","_small","_old","_dead","_ancient"):
        if base.endswith(suf) and maps(base[:-len(suf)]): return True
    return False
def remove_tree(ref):
    return ('/trees/' in ref) and maps(ref.split('/')[-1])
pop=json.load(open("dtpop.json")); dtcov=set()
for e in pop:
    if isinstance(e.get('select'),str):
        sp=e['apply'].get('species',{}); sp=sp.get('random',sp) if isinstance(sp,dict) else {}
        if sp: dtcov.add(e['select'])
def pf_group_cf(g):
    o=read(f"{SL}/placed_feature/pf_foliage/groups/{g}.json"); return o.get('feature') if o else None
triples=[]
for bp in glob.glob(f"{SL}/biome/*.json"):
    biome="still_life:"+os.path.basename(bp)[:-5]
    if biome not in dtcov: continue
    b=read(bp)
    if not b or 'features' not in b: continue
    for g in set(re.findall(r'still_life:pf_foliage/groups/([a-z_]+)', json.dumps(b['features']))):
        cf=pf_group_cf(g)
        if cf and '/groups/' in cf: triples.append((biome,g,cf))
for d in (f"{OUT}/placed_feature/pf_foliage/groups", f"{OUT}/configured_feature/cf_foliage/groups"):
    os.makedirs(d,exist_ok=True)
    for f in glob.glob(d+"/*.json"): os.remove(f)
# no-op placed feature (references a real cf, count:0 -> places nothing) so removing
# tree slots from a random_selector does NOT boost bush frequency.
NOOP="still_life:pf_foliage/noop"
os.makedirs(f"{OUT}/placed_feature/pf_foliage",exist_ok=True)
json.dump({"feature":"still_life:cf_foliage/bushes/azalea_bush","placement":[{"type":"minecraft:count","count":0}]},
          open(f"{OUT}/placed_feature/pf_foliage/noop.json","w"),indent=1)
dec={}
for _,_,cf in triples:
    if cf in dec: continue
    o=read(f"{SL}/configured_feature/{cf.split(':',1)[1]}.json")
    if not o or o.get('type')!='minecraft:random_selector': dec[cf]=('skip',); continue
    feats=o['config'].get('features',[]); default=o['config'].get('default')
    removed=[e for e in feats if remove_tree(e.get('feature',''))]
    if not removed: dec[cf]=('skip',); continue
    kept=[e for e in feats if not remove_tree(e.get('feature',''))]
    if kept:
        newfeats=[]
        for e in feats:
            if remove_tree(e.get('feature','')):
                newfeats.append({"chance":e.get('chance',0.1),"feature":NOOP})
            else:
                newfeats.append(e)
        nd=default if (default and not remove_tree(default)) else NOOP
        dec[cf]=('filter',{"type":"minecraft:random_selector","config":{"default":nd,"features":newfeats}})
    else: dec[cf]=('drop',)
filt=[]; dropg=set(); skip=[]
for cf,d0 in dec.items():
    name=cf.split('/')[-1]
    if d0[0]=='filter': json.dump(d0[1],open(f"{OUT}/configured_feature/cf_foliage/groups/{name}.json","w"),indent=1); filt.append(name)
    elif d0[0]=='skip': skip.append(name)
for biome,g,cf in triples:
    if dec.get(cf,('',))[0]=='drop':
        json.dump({"feature":cf,"placement":[{"type":"minecraft:count","count":0}]},open(f"{OUT}/placed_feature/pf_foliage/groups/{g}.json","w"),indent=1); dropg.add(g)
print(f"FILTER (keep bushes only): {len(filt)}")
print(f"DROP count:0 (pure trees): {sorted(dropg)}")
print(f"SKIP (no mapped trees / bush-only): {sorted(skip)}")
