import json, os, glob, re
SL="SL/data/still_life/worldgen"
OUT="/home/michael/projects/new-haven/pack/datapacks/zz_newhaven_dt_trees/data/still_life/worldgen"
def read(p):
    try: return json.load(open(p))
    except: return None
TREE_BASES=set("oak oak_large oak_ancient oak_old oak_old_large mopane teak birch birch_large birch_dead spruce spruce_large spruce_small douglas_fir douglas_fir_large willow willow_dead acacia acacia_large mahogany mahogany_large kapok kapok_small red_mangrove cypress pine larch cedar olive olive_large beech beech_large dead_tree fir linden white_mangrove black_pine marula marula_old baobab baobab_large".split())
def maps(base):
    if base in TREE_BASES: return True
    for suf in ("_sparse","_noise","_common","_additional","_large","_small","_old","_dead","_ancient"):
        if base.endswith(suf) and maps(base[:-len(suf)]): return True
    return False
def is_tree(ref): return '/trees/' in ref and maps(ref.split('/')[-1])
def is_bush(ref): return '/bushes/' in ref
pop=json.load(open("dtpop.json")); dtcov=set()
for e in pop:
    if isinstance(e.get('select'),str):
        sp=e['apply'].get('species',{}); sp=sp.get('random',sp) if isinstance(sp,dict) else {}
        if sp: dtcov.add(e['select'])
def pf_group_cf(g):
    o=read(f"{SL}/placed_feature/pf_foliage/groups/{g}.json"); return o.get('feature') if o else None
# biome -> its groups
biome_groups={}
for bp in glob.glob(f"{SL}/biome/*.json"):
    biome="still_life:"+os.path.basename(bp)[:-5]
    if biome not in dtcov: continue
    b=read(bp)
    if not b or 'features' not in b: continue
    biome_groups[biome]=set(re.findall(r'still_life:pf_foliage/groups/([a-z_]+)', json.dumps(b['features'])))
# classify each group: cf, has trees, tree_sum vs bush_sum, has bushes
groups={}
for gs in biome_groups.values():
    for g in gs:
        if g in groups: continue
        cf=pf_group_cf(g)
        if not cf or '/groups/' not in cf: groups[g]=None; continue
        o=read(f"{SL}/configured_feature/{cf.split(':',1)[1]}.json")
        if not o or o.get('type')!='minecraft:random_selector': groups[g]=None; continue
        feats=o['config'].get('features',[]); default=o['config'].get('default')
        tsum=sum(e.get('chance',0) for e in feats if is_tree(e.get('feature','')))
        bsum=sum(e.get('chance',0) for e in feats if is_bush(e.get('feature','')))
        groups[g]=dict(cf=cf,o=o,feats=feats,default=default,has_tree=tsum>0,has_bush=bsum>0,tree_dom=tsum>=bsum)
# decide: tree-dominant -> DROP (bushes come from elsewhere); shrub-dominant -> FILTER full; no-tree -> SKIP
decision={}  # group -> 'drop'|'filter'|'filterfull'|'skip'
for g,info in groups.items():
    if info is None: decision[g]='skip'; continue
    if not info['has_tree']: decision[g]='skip'
    elif info['tree_dom']: decision[g]='drop'
    else: decision[g]='filterfull'
# rescue: biomes with NO surviving bush source -> convert their dropped tree groups to reduced-filter
def surviving_bush(biome):
    return [g for g in biome_groups[biome] if groups.get(g) and groups[g]['has_bush'] and decision.get(g) in ('filter','filterfull','skip','reduce')]
rescued=set()
for biome,gs in biome_groups.items():
    if not surviving_bush(biome):
        # rescue the biggest-bush dropped group in this biome
        cands=[g for g in gs if decision.get(g)=='drop' and groups[g]['has_bush']]
        for g in cands: decision[g]='reduce'; rescued.add(g)
# write
for d in (f"{OUT}/placed_feature/pf_foliage/groups", f"{OUT}/configured_feature/cf_foliage/groups"):
    os.makedirs(d,exist_ok=True)
    for f in glob.glob(d+"/*.json"): os.remove(f)
NOOP="still_life:pf_foliage/noop"
os.makedirs(f"{OUT}/placed_feature/pf_foliage",exist_ok=True)
json.dump({"feature":"still_life:cf_foliage/bushes/azalea_bush","placement":[{"type":"minecraft:count","count":0}]}, open(f"{OUT}/placed_feature/pf_foliage/noop.json","w"),indent=1)
def build_filter(info, bush_scale=1.0):
    newf=[]
    for e in info['feats']:
        f=e.get('feature','')
        if is_tree(f): newf.append({"chance":e.get('chance',0.1),"feature":NOOP})
        elif is_bush(f): newf.append({"chance":round(e.get('chance',0.1)*bush_scale,4),"feature":f})
        else: newf.append(e)
    nd=info['default'] if (info['default'] and not is_tree(info['default'])) else NOOP
    return {"type":"minecraft:random_selector","config":{"default":nd,"features":newf}}
counts={'drop':0,'filter':0,'reduce':0,'skip':0,'filterfull':0}
# apply per-group; for drop, count:0 every pf group referencing that group across DT biomes
for g,dec in decision.items():
    info=groups.get(g)
    counts[dec]=counts.get(dec,0)+1
    if dec in ('filterfull','filter'):
        json.dump(build_filter(info,1.0), open(f"{OUT}/configured_feature/cf_foliage/groups/{info['cf'].split('/')[-1]}.json","w"),indent=1)
    elif dec=='reduce':
        json.dump(build_filter(info,0.35), open(f"{OUT}/configured_feature/cf_foliage/groups/{info['cf'].split('/')[-1]}.json","w"),indent=1)
    elif dec=='drop':
        json.dump({"feature":info['cf'],"placement":[{"type":"minecraft:count","count":0}]}, open(f"{OUT}/placed_feature/pf_foliage/groups/{g}.json","w"),indent=1)
print("decisions:", {k:v for k,v in counts.items() if v})
print("rescued (kept reduced bushes, no other shrub source):", sorted(rescued))
# final bare-check
bad=[b.split(':')[-1] for b in biome_groups if not surviving_bush(b)]
print("biomes still bare of shrubs:", bad if bad else "NONE")
