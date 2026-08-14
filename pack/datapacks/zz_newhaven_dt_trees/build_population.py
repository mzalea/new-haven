import json, os, re, glob
SL="SL/data/still_life/worldgen"
SRC="/home/michael/projects/new-haven/mods/newhaven-trees/src/trees/newhaven/world_gen/default.json"
OUT="/home/michael/projects/new-haven/pack/datapacks/zz_newhaven_dt_trees/data/still_life/worldgen"
def read(p):
    try: return json.load(open(p))
    except: return None
# --- SL tree basename -> DT species (from generate.py TREE_MAP + map_tree) ---
TREE_MAP={
 "oak":"dynamictrees:oak","oak_large":"dynamictrees:oak","oak_ancient":"dynamictrees:oak","oak_old":"dynamictrees:oak","oak_old_large":"dynamictrees:oak","mopane":"dynamictrees:oak","teak":"dynamictrees:oak",
 "birch":"dynamictrees:birch","birch_large":"dynamictrees:tall_birch","birch_dead":"dynamictrees:birch",
 "spruce":"dynamictrees:spruce","spruce_large":"dynamictrees:mega_spruce","spruce_small":"dynamictrees:spruce","douglas_fir":"dynamictrees:spruce","douglas_fir_large":"dynamictrees:mega_spruce",
 "willow":"dynamictrees:dark_oak","willow_dead":"dynamictrees:dark_oak",
 "acacia":"dynamictrees:acacia","acacia_large":"dynamictrees:acacia","mahogany":"dynamictrees:jungle","mahogany_large":"dynamictrees:mega_jungle","kapok":"dynamictrees:mega_jungle","kapok_small":"dynamictrees:jungle","red_mangrove":"dynamictrees:mangrove",
 "cypress":"newhaven:cypress","pine":"newhaven:pine","larch":"newhaven:larch","cedar":"newhaven:cedar","olive":"newhaven:olive","olive_large":"newhaven:olive",
 "beech":"newhaven:beech","beech_large":"newhaven:beech","dead_tree":"newhaven:beech","fir":"newhaven:fir","linden":"newhaven:linden","white_mangrove":"newhaven:white_mangrove","black_pine":"newhaven:black_pine",
 "marula":"newhaven:marula","marula_old":"newhaven:marula","baobab":"newhaven:baobab","baobab_large":"newhaven:baobab","palm_crown":None,
}
def map_tree(base):
    if base in TREE_MAP: return TREE_MAP[base]
    for suf in ("_sparse","_noise","_common","_additional"):
        if base.endswith(suf): return map_tree(base[:-len(suf)])
    for suf in ("_large","_small","_old","_dead","_ancient"):
        if base.endswith(suf) and base[:-len(suf)] in TREE_MAP: return TREE_MAP[base[:-len(suf)]]
    return None
# --- resolve a biome's tree composition {sl_base: weight} following random_selectors ---
def resolve(ref, w, acc, seen):
    key=(ref,round(w,4))
    if ref in seen and seen[ref]>=w: return
    seen[ref]=w
    if '/trees/' in ref:
        base=ref.split('/')[-1]; acc[base]=acc.get(base,0)+w; return
    if '/bushes/' in ref: return
    body=ref.split(':',1)[1]
    o=read(f"{SL}/{'placed_feature' if body.startswith('pf_') else 'configured_feature'}/{body}.json")
    if not o: return
    cfg=o.get('config',{})
    if o.get('type')=='minecraft:random_selector':
        for e in cfg.get('features',[]):
            resolve(e['feature'], w*e.get('chance',0.1), acc, dict(seen))
        if cfg.get('default'): resolve(cfg['default'], w*0.3, acc, dict(seen))
    else:
        for s in re.findall(r'still_life:(?:cf|pf)_[a-z_]+/[a-z_/]+', json.dumps(o)):
            resolve(s, w, acc, dict(seen))
# --- intensity (density) ---
def pf_intensity(pf):
    o=read(f"{SL}/placed_feature/{pf.split(':',1)[1]}.json")
    if not o: return 0.0
    v=1.0
    for m in o.get('placement',[]):
        t=m.get('type','')
        if t=='minecraft:count':
            c=m.get('count',0); c=c.get('value',c.get('max_inclusive',1)) if isinstance(c,dict) else c
            v*=(c if isinstance(c,(int,float)) else 1)
        elif t=='minecraft:noise_based_count': v*=m.get('noise_to_count_ratio',1)*2
        elif t=='minecraft:rarity_filter': v/=max(1,m.get('chance',1))
        elif t=='minecraft:count_on_every_layer': v*=m.get('count',1)
    return v
def tier(i):
    # DT: treeRadius=(1-density)*9 clamp[2,8]; LOWER density = BIGGER tree. density->size, chance/forestness->fullness.
    if i>=130: return ("noise() * 0.5",1.0,1.0)
    if i>=60:  return ("noise() * 0.55",0.9,0.6)
    if i>=25:  return ("noise() * 0.45",0.65,0.35)
    return ("noise() * 0.35",0.5,None)

pop=json.load(open("dtpop.json")); dtcov=set()
for e in pop:
    if isinstance(e.get('select'),str):
        sp=e['apply'].get('species',{}); sp=sp.get('random',sp) if isinstance(sp,dict) else {}
        if sp: dtcov.add(e['select'])

# Build full-fidelity population entries + collect intensity
newpop={}
biome_groups={}
for bp in glob.glob(f"{SL}/biome/*.json"):
    biome="still_life:"+os.path.basename(bp)[:-5]
    if biome not in dtcov: continue
    b=read(bp)
    if not b or 'features' not in b: continue
    groups=set(re.findall(r'still_life:pf_foliage/groups/([a-z_]+)', json.dumps(b['features'])))
    biome_groups[biome]=groups
    acc={}; inten=0.0
    for g in groups:
        resolve(f"still_life:pf_foliage/groups/{g}", 1.0, acc, {})
        pf=read(f"{SL}/placed_feature/pf_foliage/groups/{g}.json")
        if pf:
            cf=read(f"{SL}/configured_feature/{pf['feature'].split(':',1)[1]}.json")
            if cf and '/trees/' in json.dumps(cf): inten+=pf_intensity(f"still_life:pf_foliage/groups/{g}")
    # map to DT species, aggregate
    dt={}
    for base,w in acc.items():
        s=map_tree(base)
        if s: dt[s]=dt.get(s,0)+w
    if not dt: continue
    # boost tall/mega variants so the canopy reads TALL (SL's large variants were dominant)
    for tall,reg in (("dynamictrees:mega_spruce","dynamictrees:spruce"),
                     ("dynamictrees:tall_birch","dynamictrees:birch"),
                     ("dynamictrees:mega_jungle","dynamictrees:jungle")):
        if tall in dt:
            dt[tall]=max(dt[tall], dt.get(reg,0))
    mx=max(dt.values())
    species={s:max(1,round(6*w/mx)) for s,w in sorted(dt.items(),key=lambda x:-x[1])}
    dens,ch,fo=tier(inten)
    ap={"species":{"random":species},"density":dens,"chance":ch}
    if fo is not None: ap["forestness"]=fo
    if inten>=130: ap["multipass"]=True   # dense forests: 2nd pass fills gaps between big trees
    newpop[biome]={"_comment":f"still_life:{biome.split(':')[-1]} full-fidelity mirror (int={round(inten)})","select":biome,"apply":ap}

# merge into existing default.json (preserve non-DT/0-species entries + ordering)
d=json.load(open(SRC)); out=[]
seen=set()
for e in d:
    sel=e.get('select')
    if isinstance(sel,str) and sel in newpop:
        out.append(newpop[sel]); seen.add(sel)
    else:
        out.append(e)
for sel,e in newpop.items():
    if sel not in seen: out.append(e)
json.dump(out, open(SRC,'w'), indent=2)
print(f"rebuilt {len(newpop)} biome population entries (full SL species mirror + density tiers)")
# show the taiga + a few the user cares about
for sel in ('still_life:cold_taiga_clearings','still_life:cold_taiga','still_life:warm_temperate_clearings','still_life:temperate_forest','still_life:mediterranean_forest'):
    if sel in newpop:
        ap=newpop[sel]['apply']; print(f"  {sel.split(':')[-1]}: {list(ap['species']['random'].items())}  dens={ap['density']}/{ap['chance']}/{ap.get('forestness','-')}")
