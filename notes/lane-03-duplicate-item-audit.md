# Pack-wide duplicate-item audit — Lane 03 §11.6 (pack-wide)

Answers the captain goal "no duplicate items from separate mods" and Lane 03
open question §11.6 ("which duplicate foods should be hidden"). Pack-wide scan of
all 109 jars in `server/data/mods`.

## Method (and its limits)

Scanned every jar's `assets/<ns>/lang/en_us.json`, kept only ids that are
**actually registered** (have a `blockstates/` or `models/item/` file in their own
jar), and flagged display names that appear under 2+ mod namespaces. Registration
gating matters: an unfiltered name scan reported 152 collisions, but ~half were
**dead lang keys** — e.g. `DustyDecorations` carries leftover `dustydecor:` and
`crustydustydecor:` translation keys from predecessor mods it absorbed, with zero
registered blocks behind them (0 blockstates, 0 item models). Those create no JEI
entries. Gated count: **70 true collisions**.

Two things this scan does **not** catch, so treat them as separate follow-ups:
- **Same item, different name** — e.g. one mod's "Sea Salt" vs another's "Salt".
  Notably, the scan found **no duplicated food ingredients** — the cooking mods
  (Farmer's Delight, Ocean's Delight, Vinery, Meadow, Beach Party, Aquaculture
  Delight) are **additive**, each adding distinct dishes, not re-adding salt/flour/
  rice/tomato. So the §11.6 "duplicate food" worry is small at the item level; the
  real overlap is **decor/building blocks, copycats, and fish species**.
- **Functional duplicates** — differently-named items doing the same job (multiple
  lanterns, graves, backpacks). Needs a mod-role pass, not a name scan.

## Findings, ranked

### 1. Copycats — registered three times (12 blocks) · Lane 04
`copycats:*` (Copycats+) duplicates `create_connected:*` copycat blocks, and both
duplicate Create's built-in `create:copycat_base`. Every copycat shape collides:
base, beam, block, board, box, catwalk, fence, fence_gate, slab, stairs,
vertical_step, wall. **Action:** confirm whether standalone `copycats` (Copycats+)
is redundant now that `create_connected` registers the same copycat set — if
`create_connected` covers them and nothing depends on `copycats`, cut Copycats+.
Check the dependency direction first. (Earlier flagged as "entangled" — this scan
shows the entanglement is a genuine 3-way duplicate.)

### 2. Cushions — dustydecorations vs interiors (16 blocks, all colors) · Lane 07
Both register a full set of 16 colored cushions. **Action:** pick one owner and
JEI-hide the other's set. `interiors` is the Create furniture mod (cushions pair
with its chairs); `dustydecorations` is nautical decor. Recommend interiors owns
cushions; hide `dustydecorations:*_cushion`. Captain call on which.

### 3. hearth_and_timber overlap cluster · Lane 07 — mod-level review
`hearth_and_timber` (timber-framing build mod) collides across five other mods:
- 8 wooden **windows** (acacia/birch/cherry/dark_oak/jungle/mangrove/oak/spruce) vs `create:*_window`
- **thatch** slab + stairs vs `beachparty:thatch_*`
- **timber frame** vs `supplementaries:timber_frame`
- **dark cherry beam** vs `vinery:dark_cherry_beam`
- **pine railing** vs `meadow:pine_railing`
**Action:** hearth_and_timber earns a keep/cut review — a large share of what it
adds is already covered by Create + Supplementaries + Beach Party + Vinery + Meadow.
If kept, JEI-hide the windows (Create's are the canonical ones). Captain call.

### 4. Fish species — aquaculture vs upgrade_aquatic · Lane 02 (SEA_SPEC)
Both add **jellyfish** and **perch** (buckets collide by name; raw fish likely
overlap too under different names). Also `driftwood` (aquaculture item vs
upgrade_aquatic block — different things, coincidental). **Action:** reconcile
against SEA_SPEC — decide the canonical fish mod per shared species and restrict
the other, so the catch tables and JEI don't show two perch/jellyfish.

### 5. create vs createdeco — bars/doors/windows (6) · Lane 04 — minor
`createdeco` re-registers `andesite_bars`, `brass_bars`, `copper_bars`,
`andesite_door`, `brass_door`, `industrial_iron_window` + pane as its own items.
Low harm (decor palette), but JEI-hide the createdeco copies if you want one entry
per block.

### 6. True material duplicates (2) · unify via tag or hide
- **copper nugget** — `create:copper_nugget` vs `spelunkery:copper_nugget`. Same
  item; already share `c:nuggets/copper`. Hide one from JEI, keep both craftable.
- **limestone** — `create:limestone` vs `meadow:limestone`. Two different-looking
  stones sharing a name. Rename-in-lang or hide one; low priority.

### 7. Cooking stations — cutting board (FD vs cookingforblockheads) · Lane 03
Both add a functional cutting board. `farmersdelight:cutting_board` is the one the
whole cooking economy is built on. **Action:** hide/disable
`cookingforblockheads:cutting_board` (or confirm CfB's is wanted for its own
recipes). The **cooking pot** collision (FD functional vs `dustydecorations`
decorative) is coincidental — keep both.

### 8. Coincidental name clashes — no action
Different items that happen to share a display name; keep both:
`wrench` (create tool vs supplementaries tool), `speedometer` (create block vs
supplementaries item), `void upgrade` (backpacks vs drawers — different systems),
`camera` (camerapture vs decor blocks), `music disc` (10 distinct discs), `globe`,
`doormat`, `oil lantern`, `paper lantern`, `flower box`, `basket`, `timber frame`
(already in #3), `fish bones` (aquaculture item vs decor), `message in a bottle`
(item vs decor), `rope` (see below), `smithing template` (dragons_plus is being
cut).

`rope` is a 4-way name clash (`create` pulley rope, `farmersdelight` + `supplementaries`
climbable ropes, `dustydecorations` decor) — different functions, but four "Rope"
entries read as clutter. Optional lang-rename, not a cut.

## Captain calls (escalations)

1. **Copycats+ cut?** — is standalone `copycats` redundant with `create_connected`'s
   copycat set (pending a dependency check)?
2. **Cushion owner** — interiors (recommended) or dustydecorations?
3. **hearth_and_timber keep/cut** — much of it duplicates Create/Supplementaries/
   Beach Party/Vinery/Meadow. Worth its slot?
4. **Fish species canonicalization** — aquaculture vs upgrade_aquatic for jellyfish/
   perch (and a full species-overlap check for Lane 02).

None block anything — this is an audit. Fixes are follow-on lane work owned by the
lanes noted above; the mechanism for all JEI-hides is the client-pack JEI blacklist
(Lane 10), same as the Create declutter list (`notes/create-declutter.md`).

## Re-running the scan

```python
# scan all jars: registered (blockstate/item-model) ids whose display name
# collides across 2+ namespaces. Reads server/data/mods/*.jar.
import zipfile, json, os, re, glob, collections
MODS = "server/data/mods"
real, kind = set(), {}
for jar in glob.glob(os.path.join(MODS, "*.jar")):
    try: z = zipfile.ZipFile(jar)
    except Exception: continue
    for n in z.namelist():
        mb = re.match(r"assets/([^/]+)/blockstates/([^/]+)\.json$", n)
        mi = re.match(r"assets/([^/]+)/models/item/([^/]+)\.json$", n)
        if mb: rid=f"{mb[1]}:{mb[2]}"; real.add(rid); kind.setdefault(rid,'block')
        if mi: rid=f"{mi[1]}:{mi[2]}"; real.add(rid); kind.setdefault(rid,'item')
names = collections.defaultdict(dict)
for jar in glob.glob(os.path.join(MODS, "*.jar")):
    try: z = zipfile.ZipFile(jar)
    except Exception: continue
    for n in z.namelist():
        if not re.match(r"assets/[^/]+/lang/en_us\.json$", n): continue
        try: data = json.loads(z.read(n).decode("utf-8","ignore"))
        except Exception: continue
        for key,val in data.items():
            km = re.match(r"(?:item|block)\.([a-z0-9_]+)\.([a-z0-9_/]+)$", key)
            if not km or not isinstance(val,str) or not val.strip(): continue
            rid=f"{km[1]}:{km[2]}"
            if rid in real: names[val.strip().lower()].setdefault(km[1],set()).add(rid)
for nm,d in sorted(names.items()):
    if len(d)>=2: print(nm, sorted(d))
```
