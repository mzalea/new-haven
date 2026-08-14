import json, os, glob, re
SL="SL/data/still_life/worldgen"
OUT="/home/michael/projects/new-haven/pack/datapacks/zz_newhaven_dt_trees/data/still_life/worldgen"
def read(p):
    try: return json.load(open(p))
    except: return None
# species DT can grow -> remove SL version (DT owns). palm excluded (kept for beaches).
DT_REMOVE={'spruce','birch','oak','acacia','jungle','baobab','marula','beech','cypress',
           'olive','fir','larch','black_pine','linden','pine','mangrove'}
def is_dead(n): return 'dead' in n or 'snag' in n or 'stump' in n
def fam(n):
    n=n.split('/')[-1]
    for k in ['black_pine','spruce','birch','oak','acacia','jungle','mangrove','beech','pine',
              'larch','cedar','olive','cypress','baobab','marula','palm','fir','linden','willow','mahogany','mopane']:
        if n.startswith(k): return k
    return n
def remove_tree(featref):
    n=featref.split('/')[-1]
    return ('/trees/' in featref) and (fam(featref) in DT_REMOVE) and (not is_dead(n))

pop=json.load(open("dtpop.json"))
dtcov=set()
for e in pop:
    if isinstance(e.get('select'),str):
        sp=e['apply'].get('species',{}); sp=sp.get('random',sp) if isinstance(sp,dict) else {}
        if sp: dtcov.add(e['select'])
def pf_group_cf(g):
    o=read(f"{SL}/placed_feature/pf_foliage/groups/{g}.json"); return o.get('feature') if o else None

# clean prior overrides
for d in (f"{OUT}/placed_feature/pf_foliage/groups", f"{OUT}/configured_feature/cf_foliage/groups"):
    os.makedirs(d,exist_ok=True)
    for f in glob.glob(d+"/*.json"): os.remove(f)

# collect target cfs from DT-covered biomes' groups
targets={}
for bp in glob.glob(f"{SL}/biome/*.json"):
    biome="still_life:"+os.path.basename(bp)[:-5]
    if biome not in dtcov: continue
    b=read(bp)
    if not b or 'features' not in b: continue
    for g in set(re.findall(r'still_life:pf_foliage/groups/([a-z_]+)', json.dumps(b['features']))):
        cfref=pf_group_cf(g)
        if cfref and '/groups/' in cfref: targets[cfref]=True

filtered=[]; unchanged=[]
for cfref in targets:
    o=read(f"{SL}/configured_feature/{cfref.split(':',1)[1]}.json")
    if not o or o.get('type')!='minecraft:random_selector': continue
    feats=o['config'].get('features',[])
    default=o['config'].get('default')
    kept=[e for e in feats if not remove_tree(e.get('feature',''))]
    removed=[e['feature'].split('/')[-1] for e in feats if remove_tree(e.get('feature',''))]
    if not removed: unchanged.append(cfref.split('/')[-1]); continue
    if default and remove_tree(default):
        # pick a kept feature as new default (prefer a bush)
        bush=[e['feature'] for e in kept if '/bushes/' in e.get('feature','')]
        default = bush[0] if bush else (kept[0]['feature'] if kept else default)
    name=cfref.split('/')[-1]
    json.dump({"type":"minecraft:random_selector","config":{"default":default,"features":kept}},
              open(f"{OUT}/configured_feature/cf_foliage/groups/{name}.json","w"), indent=1)
    filtered.append((name, removed))
print(f"FILTERED groups (removed DT-owned tree species, kept bushes+specialty): {len(filtered)}")
for n,rem in sorted(filtered): print(f"  {n}: removed {sorted(set(rem))}")
print(f"\nUNCHANGED (only specialty/dead trees, nothing to remove): {sorted(unchanged)}")

# recompute population gaps under this rule: SL species removed that DT doesn't plant in that biome
dtpop={}
for e in pop:
    if isinstance(e.get('select'),str):
        sp=e['apply'].get('species',{}); sp=sp.get('random',sp) if isinstance(sp,dict) else {}
        if sp: dtpop[e['select']]={fam(k) for k in sp}
def resolve_species(ref,seen=None):
    if seen is None: seen=set()
    if ref in seen: return set()
    seen.add(ref)
    if '/trees/' in ref: return {ref.split('/')[-1]}
    body=ref.split(':',1)[1]
    p=f"{SL}/{'placed_feature' if body.startswith('pf_') else 'configured_feature'}/{body}.json"
    o=read(p)
    if not o: return set()
    out=set()
    for s in re.findall(r'still_life:(?:cf|pf)_[a-z_]+/[a-z_/]+', json.dumps(o)): out|=resolve_species(s,seen)
    return out
print("\nPOPULATION GAPS (DT-owned species removed from SL but DT doesn't plant it here):")
for bp in glob.glob(f"{SL}/biome/*.json"):
    biome="still_life:"+os.path.basename(bp)[:-5]
    if biome not in dtcov: continue
    b=read(bp)
    if not b or 'features' not in b: continue
    slsp=set()
    for g in set(re.findall(r'still_life:pf_foliage/groups/[a-z_]+', json.dumps(b['features']))):
        slsp|=resolve_species(g)
    removed_fams={fam(s) for s in slsp if fam(s) in DT_REMOVE and not is_dead(s)}
    gap=sorted(removed_fams - dtpop.get(biome,set()))
    if gap: print(f"  {biome.split(':')[-1]}: +{gap}   (DT plants {sorted(dtpop.get(biome,set()))})")
