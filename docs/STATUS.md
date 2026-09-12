# New Haven — STATUS

Single source of truth for what's in flight. Update this the moment work lands —
a stale board is what caused the last round of re-doing already-merged work.

_Last updated: 2026-09-12 — `main` at `#225` (Patchouli book component)._

---

## Now

- **`main` is clean and current.** Local was 45 commits behind with a dirty tree
  that turned out to be a stale re-implementation of work already upstream; it was
  salvaged to `salvage/stale-main-2026-09-11` and discarded.
- **Pipeline is green.** CI + Deploy Beta on every push to `main`; Deploy Prod is
  gated behind a promote PR to `release/prod`. All self-hosted Arcturus runners.
- **In progress:** Update 0 (housekeeping) + Update 2 (this board) — branch
  `chore/housekeeping-2026-09-12`.

## Open checks

- [ ] **Prod promotion lag.** `next-sprint-plan.md` HOLD said "PRs 203–208 must land
      in prod." Main is at #225, so they're in `main` — confirm they're promoted to
      `release/prod`/prod before treating the HOLD as clear.
- [ ] **Pre-crash thread.** Identify what was being worked on before the last crash
      so the right ahead>0 branch is preserved (see Cleanup).

---

## The dirt map (where scattered work lives)

| Location | State | Action |
|---|---|---|
| `~/projects/new-haven` (canonical) | on `main`, clean, current | working root |
| `~/worktrees/new-haven/*` (segmented) | ~17 worktrees, mostly on merged branches | prune merged |
| `~/worktrees/dog-movement` (stray, old flat layout) | wrong location | move or prune |
| `/tmp/opencode/*`, `/tmp/worktrees/*` | **gone** (reboot wiped `/tmp`) | pruned ✓ |
| local branches | ~50; ~30 provably merged (ahead 0), ~19 ahead>0 | see Cleanup |

**Structural finding — why it feels like chaos:** the workflow (squash-merge +
many agent branches + `main` keeps evolving the same files) leaves **no reliable
merge marker**. Both patch-id (`git cherry`) and content reverse-apply false-positive
these branches as "unmerged." By **name**, every ahead>0 branch maps to a landed PR
(bird→#219, good-pets→#211, field-guide→#218, travel-balance→#224, patchouli-book→#225,
onboarding/compact-help→#217, quest-firsts, etc.). Cleanup must be name-reconciled,
not tool-detected.

---

## Cleanup status

- [x] Fast-forward `main` (45 behind → current); salvage + discard stale dirt.
- [x] `git worktree prune` — removed 19 dead `/tmp` refs.
- [x] `.gitignore` the leakage: `server/*/backups/` (13GB+ world tarballs) and `/net/`
      (Gradle/NeoForge decompiled-source drop).
- [x] Deleted 26 provably-merged (ahead-0) branches + removed 8 of their worktrees.
      Branch count 51 → 25.
- [x] **Accounted for the 20 ahead>0 branches** (content-checked, not just by name):
  - **17 are squash residue** of landed PRs — field guide (#210/#218/#225), quests
    (#212/#214/#217), birds (#219/#223), track support (#221), good pets/dog
    (#201/#211/#213/#216), travel balance (#224), core feedback (#220). Droppable.
  - `feat/workbench-feedback-board` — **genuinely unmerged**: dashboard feedback board +
    session/supervision controls (`feedback.ts`, `supervision.ts` + tests not in main).
    The one open feature. Resume or PR it.
  - `agent/dog-movement` — merged (#213) except one orphan test commit (reflection timer).
  - `agent/silent-reloads`, `agent/chat-help` — likely superseded by main's own
    `silent-reload.sh` / `HelpCommand`; glance before dropping.
- [ ] Prune the 17 residue branches once the above two are dispositioned.

**Deliberately kept back:**
- `agent/dog-movement` (+ `~/worktrees/dog-movement`) and `agent/gooddog-follow` —
  the **Good Dog recall (#179)** thread; resume target.
- `private/pack-reference` (+ worktree) — holds **52 untracked files** of a full pack
  reference/knowledge base (`PACK-REFERENCE.md`, 25 pages, fact TSVs) that exist
  **nowhere in git**. Decide: commit to the private branch, or discard.
- `plan/next-sprint` — the roadmap.
- `salvage/stale-main-2026-09-11` — the discarded stale dirt (minus 31GB backups).
  Drop once you're satisfied nothing was lost.

---

## Roadmap (from `next-sprint-plan.md` — the resume fuel)

Split into one PR ("update") per concern:

1. **Wildlife restart verify** — closes #151. Ops check; trivial unless config reverts.
2. **Good Dog recall** — #179 remainder: goat-horn whistle + mode feedback; builds on #201.
3. **Axe durability parity** — #175. One Core mixin + 2 unit tests.
4. **Land-claim first-join quest** — #62. SNBT entry in the Getting Settled chain.
5. **Nether 1:1 / elder portals** — user request; substantial, own sub-sprint.
   - NeoForge 21.1.235 `IBlockStateExtension::isPortalFrame` → bedrock frame, no engine patch.
   - `coordinate_scale` is global → two portal block types w/ separate POI types
     (`minecraft:nether_portal`/`NETHER_PORTAL` = 1:1; `newhaven_core:elder_portal`/
     `ELDER_PORTAL_POI` = 8:1). Lazy startup migration converts existing portals.
   - **Pending decision:** break+rebuild a portal → ordinary (Option A) or retain elder
     until `/nhportal elder` (Option C)?
   - Stale: **#174** (saddle fishing) already shipped in `zz_newhaven_loot_cleanup`
     fishing/treasure.json — just close it.

---

## Pipeline: cheaper + more efficient (Update 1)

Runner-time waste to fix (all touch `.github/workflows/`, so pushing needs the
token's `workflow` OAuth scope — `gh auth refresh -s workflow`, captain-interactive):

- **Deploy jobs rebuild jars cold every push.** `ci.yml` caches `~/.gradle`;
  `deploy-beta.yml` and `deploy-prod.yml` do **not** → every merge cold-builds the
  deploy set CI just built. Mirror CI's `actions/cache` step into both.
- **Beta redeploys on every `main` push** — even docs/datapack-only changes trigger a
  full jar rebuild + beta restart. Gate it on a shippable-mod change.

"AI/LLM cheaply": there is **no model step in the pipeline** to trim. The token waste
is agent work re-doing merged work on stale checkouts (the mess this board prevents)
+ right-sizing models (mechanical edits → Sonnet, deploy-safety/workflow → Opus).

---

## The update plan

- **Update 0** — Housekeeping (this branch): FF main, prune worktrees, gitignore leak. _(in progress)_
- **Update 1** — Pipeline: cache deploy builds + skip no-op beta.
- **Update 2** — This board. _(in progress)_
- **Updates 3–7** — Roadmap items 1–5, one PR each.
