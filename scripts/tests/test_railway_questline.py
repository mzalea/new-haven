"""Structural + contract + delivery-parity tests for the railway questline.

Covers the Engineering & Rail FTB Quests chapter, the Create config/recipe
contracts it depends on, and the reproducible delivery of the FTB mod set +
tracked quest source to both server environments.

FTB Quests stores chapters as SNBT (JSON-ish, unquoted keys, `d`-suffixed
doubles, comma-optional). Rather than pull a full SNBT parser into CI, this
module carries a tiny string-aware block splitter that is sufficient for the
regular shape these files have (a `quests: [ {...} {...} ]` array of flat quest
objects). Everything is stdlib-only.

Run just this file:
    python3 -m unittest scripts.tests.test_railway_questline -v
"""

import re
import subprocess
import tempfile
import tomllib
import unittest
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
QUESTS_DIR = REPO_ROOT / "pack/config/ftbquests/quests/chapters"
ENGINEERING = QUESTS_DIR / "engineering.snbt"
CREATE_SERVER_TOML = REPO_ROOT / "server/config-overrides/create-server.toml"
TRACK_RECIPE = (
    REPO_ROOT
    / "pack/datapacks/zz_newhaven_create_tweaks/data/create/recipe/sequenced_assembly/track.json"
)
PROD_COMPOSE = REPO_ROOT / "server/compose.yml"
BETA_COMPOSE = REPO_ROOT / "server/beta/compose.yml"
PROD_DEPLOY = REPO_ROOT / "scripts/deploy/prod-deploy.sh"
BETA_DEPLOY = REPO_ROOT / "scripts/deploy/beta-deploy.sh"
PROD_WORKFLOW = REPO_ROOT / ".github/workflows/deploy-prod.yml"
MODLIST = REPO_ROOT / "docs/modlist.md"
GEN_CLIENT_PACK = REPO_ROOT / "scripts/gen-client-pack.sh"

# Same pattern the client-pack generator uses to lift the FTB jars off the
# compose. Kept in step with scripts/gen-client-pack.sh on purpose.
FTB_URL_RE = re.compile(r"https://mediafilez\.forgecdn\.net/[^ \"]*ftb-[^ \"]*\.jar")

# The three FTB CurseForge jars that make the questline runtime reproducible.
FTB_JARS = (
    "ftb-quests-neoforge-2101.1.27.jar",
    "ftb-library-neoforge-2101.1.32.jar",
    "ftb-teams-neoforge-2101.1.10.jar",
)

# The Engineering & Rail spine, in dependency order (id -> expected title).
RAIL_SPINE = [
    ("00000060", "The Workshop"),
    ("00000061", "First Rotation"),
    ("00000062", "The Press"),
    ("00000063", "Material Processing"),
    ("00000064", "The Track Factory"),
    ("00000065", "First Fueled Train"),
    ("00000066", "Scheduled Round Trip"),
    ("00000067", "Route Survey"),
    ("00000068", "The Thousandth Block"),
    ("00000069", "The Midpoint"),
    ("0000006a", "The Last Spike"),
    ("0000006b", "Regular Service"),
]

CHECKMARK_QUESTS = [
    "00000064",
    "00000065",
    "00000066",
    "00000067",
    "00000068",
    "00000069",
    "0000006a",
    "0000006b",
]


# --- tiny SNBT block reader ---------------------------------------------------


def _balanced(text: str, start: int) -> str:
    """Return text[start:end] where text[start] opens a { } or [ ] block,
    respecting quoted strings. `end` is just past the matching close."""
    opener = text[start]
    closer = {"{": "}", "[": "]"}[opener]
    depth = 0
    in_str = False
    esc = False
    for i in range(start, len(text)):
        c = text[i]
        if in_str:
            if esc:
                esc = False
            elif c == "\\":
                esc = True
            elif c == '"':
                in_str = False
            continue
        if c == '"':
            in_str = True
        elif c == opener:
            depth += 1
        elif c == closer:
            depth -= 1
            if depth == 0:
                return text[start : i + 1]
    raise ValueError(f"unbalanced block opened at {start}")


def _block_after(text: str, key: str, opener: str) -> str | None:
    """Inner text of the `key: <opener>...<closer>` block, or None if absent."""
    m = re.search(re.escape(key) + r"\s*" + re.escape(opener), text)
    if not m:
        return None
    start = m.end() - 1
    return _balanced(text, start)[1:-1]


def _split_objects(array_text: str) -> list[str]:
    """Split the inside of a [ ... ] array into its top-level { } objects."""
    objs: list[str] = []
    depth = 0
    start = None
    in_str = False
    esc = False
    for i, c in enumerate(array_text):
        if in_str:
            if esc:
                esc = False
            elif c == "\\":
                esc = True
            elif c == '"':
                in_str = False
            continue
        if c == '"':
            in_str = True
        elif c == "{":
            if depth == 0:
                start = i
            depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0 and start is not None:
                objs.append(array_text[start : i + 1])
                start = None
    return objs


class Quest:
    def __init__(self, chunk: str):
        self.chunk = chunk
        self.id = _first(chunk, r'id:\s*"([0-9a-fA-F]+)"')
        self.title = _first(chunk, r'title:\s*"([^"]*)"')
        tasks = _block_after(chunk, "tasks:", "[") or ""
        rewards = _block_after(chunk, "rewards:", "[") or ""
        deps = _block_after(chunk, "dependencies:", "[") or ""
        self.task_types = re.findall(r'type:\s*"([^"]+)"', tasks)
        self.task_advancements = re.findall(r'advancement:\s*"([^"]+)"', tasks)
        self.reward_items = re.findall(r'item:\s*"([^"]+)"', rewards)
        self.reward_chunks = _split_objects(rewards)
        self.dependencies = re.findall(r'"([0-9a-fA-F]+)"', deps)


def _first(text: str, pattern: str) -> str | None:
    m = re.search(pattern, text)
    return m.group(1) if m else None


def _quests(path: Path) -> list[Quest]:
    text = path.read_text(encoding="utf-8")
    array = _block_after(text, "quests:", "[")
    if array is None:
        return []
    return [Quest(c) for c in _split_objects(array)]


def _all_chapter_files() -> list[Path]:
    return sorted(QUESTS_DIR.glob("*.snbt"))


# --- structural: SNBT + ids + dependencies ------------------------------------


class SnbtStructureTest(unittest.TestCase):
    def test_only_engineering_and_short_onboarding_are_shipped(self):
        self.assertEqual([path.name for path in _all_chapter_files()], [
            "companions.snbt", "engineering.snbt", "field_guide.snbt", "getting_settled.snbt",
        ])

    def test_no_chapter_title_contains_ampersand_space(self):
        """FTB Library TextComponentParser errors on '& ' in chapter titles (invalid formatting code)."""
        for path in _all_chapter_files():
            text = path.read_text(encoding="utf-8")
            title_m = re.search(r'^\s*title:\s*"([^"]*)"', text, re.MULTILINE)
            if title_m:
                self.assertNotRegex(
                    title_m.group(1), r"& ",
                    f"{path.name}: chapter title contains '& ' which FTB renders as a red error",
                )

    def test_every_chapter_parses_into_quests(self):
        for path in _all_chapter_files():
            with self.subTest(chapter=path.name):
                quests = _quests(path)
                self.assertTrue(quests, f"{path.name}: no quests parsed")
                for q in quests:
                    self.assertIsNotNone(q.id, f"{path.name}: quest with no id")
                    self.assertIsNotNone(q.title, f"{path.name}: quest {q.id} has no title")

    def test_all_object_ids_are_globally_unique(self):
        """Quest/task/reward ids must not collide across the whole book."""
        seen: dict[str, str] = {}
        dupes: list[str] = []
        for path in _all_chapter_files():
            for oid in re.findall(r'id:\s*"([0-9a-fA-F]+)"', path.read_text(encoding="utf-8")):
                if oid in seen and seen[oid] != path.name:
                    dupes.append(f"{oid} in {seen[oid]} and {path.name}")
                elif oid in seen:
                    dupes.append(f"{oid} twice in {path.name}")
                seen[oid] = path.name
        self.assertEqual(dupes, [], f"duplicate ids: {dupes}")

    def test_every_dependency_resolves_to_a_real_quest(self):
        quest_ids: set[str] = set()
        deps: list[tuple[str, str, str]] = []
        for path in _all_chapter_files():
            for q in _quests(path):
                quest_ids.add(q.id)
                for d in q.dependencies:
                    deps.append((path.name, q.id, d))
        dangling = [(c, q, d) for c, q, d in deps if d not in quest_ids]
        self.assertEqual(dangling, [], f"dependencies point at missing quests: {dangling}")


# --- short onboarding ---------------------------------------------------------


class GettingSettledTest(unittest.TestCase):
    def setUp(self):
        self.path = QUESTS_DIR / "getting_settled.snbt"
        self.text = self.path.read_text()
        self.quests = _quests(self.path)

    def test_stable_manual_entries_need_no_items_or_waiting(self):
        self.assertEqual([q.id for q in self.quests], [f"2000010{i}" for i in range(1, 6)])
        # Quests that fire automatically from real in-game actions (stat tasks).
        # 20000102 (waypoint) keeps checkmark — Xaero waypoints are purely client-side.
        STAT_QUEST_IDS = {"20000101", "20000103", "20000104", "20000105"}
        for index, quest in enumerate(self.quests, 1):
            expected_type = "stat" if quest.id in STAT_QUEST_IDS else "checkmark"
            self.assertEqual(quest.task_types, [expected_type],
                             f"quest {quest.id} must use {expected_type} task")
            self.assertEqual(quest.dependencies, [], "onboarding must be readable in any order")
            self.assertEqual(
                re.findall(r'id:\s*"([0-9a-fA-F]+)"', _block_after(quest.chunk, "tasks:", "[")),
                [f"2000110{index}"],
            )
        self.assertNotRegex(self.text, r'(?m)^\s*(?:repeatable|invisible|always_invisible):\s*true')
        self.assertNotRegex(self.text, r'(?m)^\s*(?:command|advancement|consume_items):')

    def test_rest_stat_task_fires_on_first_bed_sleep(self):
        """Verify the stat task targets the vanilla sleep stat at threshold 1.

        FTB's stat task polls stat/value on playerTick and auto-completes when the counter
        reaches the threshold. sleep_in_bed increments on a successful trySleep() call —
        once per bed use, not once per morning — so value: 1 fires on the first bed sleep
        even with No Night Skip active (players start sleeping, stat fires, night does not pass).
        """
        rest = next(q for q in self.quests if q.id == "20000103")
        tasks_block = _block_after(rest.chunk, "tasks:", "[") or ""
        task_objs = _split_objects(tasks_block)
        self.assertEqual(len(task_objs), 1, "rest quest must have exactly one task")
        stat_name = _first(task_objs[0], r'stat:\s*"([^"]+)"')
        stat_value = _first(task_objs[0], r'\bvalue:\s*(\d+)')
        self.assertEqual(stat_name, "minecraft:sleep_in_bed",
                         "rest task must track the vanilla sleep stat")
        self.assertEqual(stat_value, "1",
                         "rest task must auto-complete on the first bed sleep")

    def test_each_quest_has_a_distinct_icon(self):
        # FTB Quests 2101.1.27 reads icons via getCompound("icon") which requires a CompoundTag.
        # Plain string values are silently ignored — icons must use {id: "...", Count: 1b} form.
        string_icons = re.findall(r'(?m)^\t\t\ticon:\s*"', self.text)
        self.assertEqual(string_icons, [],
                         "quest icons must use {id: ...} compound format, not bare strings")
        icons = re.findall(r'(?m)^\t\t\ticon:\s*\{id:\s*"([^"]+)"', self.text)
        self.assertEqual(len(icons), 5, "all 5 onboarding quests need an explicit icon")
        self.assertEqual(len(set(icons)), 5, "each quest icon must be distinct")
        expected = {
            "minecraft:bread", "minecraft:compass", "minecraft:red_bed",
            "minecraft:clock", "minecraft:flowering_azalea",
        }
        self.assertEqual(set(icons), expected)

    def test_chapter_icon_uses_compound_format(self):
        """Chapter-level icon must also use compound format — same codec, same requirement."""
        string_icon = re.search(r'(?m)^\ticon:\s*"', self.text)
        self.assertIsNone(string_icon,
                          "chapter icon must use {id: ...} compound format, not a bare string")
        compound_icon = re.search(r'(?m)^\ticon:\s*\{id:\s*"([^"]+)"', self.text)
        self.assertIsNotNone(compound_icon, "getting_settled chapter must have a compound icon")
        self.assertEqual(compound_icon.group(1), "minecraft:map")

    def test_welcome_quest_triggers_on_help_stat(self):
        """Quest 20000101 auto-completes when the player runs bare /help."""
        welcome = next(q for q in self.quests if q.id == "20000101")
        tasks_block = _block_after(welcome.chunk, "tasks:", "[") or ""
        task_objs = _split_objects(tasks_block)
        self.assertEqual(len(task_objs), 1, "welcome quest must have exactly one task")
        stat_name = _first(task_objs[0], r'stat:\s*"([^"]+)"')
        stat_value = _first(task_objs[0], r'\bvalue:\s*(\d+)')
        self.assertEqual(stat_name, "newhaven_core:help_viewed",
                         "welcome task must track the help_viewed custom stat")
        self.assertEqual(stat_value, "1",
                         "welcome task must complete on the first /help invocation")
        help_cmd = (REPO_ROOT /
                    "mods/newhaven-core/src/main/java/com/newhaven/core/HelpCommand.java"
                    ).read_text()
        self.assertIn('"help_viewed"', help_cmd,
                      "HelpCommand must declare the help_viewed ResourceLocation")
        self.assertIn("player.awardStat", help_cmd,
                      "HelpCommand must award the stat when source is a ServerPlayer")

    def test_calendar_quests_trigger_on_first_login(self):
        """Quests 20000104/20000105 auto-complete on the player's first login."""
        cal_ids = {"20000104", "20000105"}
        for quest in self.quests:
            if quest.id not in cal_ids:
                continue
            tasks_block = _block_after(quest.chunk, "tasks:", "[") or ""
            task_objs = _split_objects(tasks_block)
            self.assertEqual(len(task_objs), 1,
                             f"quest {quest.id} must have exactly one task")
            stat_name = _first(task_objs[0], r'stat:\s*"([^"]+)"')
            self.assertEqual(stat_name, "newhaven_core:calendar_seen",
                             f"quest {quest.id} must track the calendar_seen stat")
        calendar_src = (REPO_ROOT /
                        "mods/newhaven-core/src/main/java/com/newhaven/core/CalendarEvents.java"
                        ).read_text()
        self.assertIn('"calendar_seen"', calendar_src,
                      "CalendarEvents must declare the calendar_seen ResourceLocation")
        self.assertIn("player.awardStat", calendar_src,
                      "CalendarEvents.onLogin must award the stat on each login")

    def test_information_is_visible_without_completing_other_entries(self):
        self.assertIn('group: ""', self.text)
        for key in (
            "hide_quest_details_until_startable", "hide_quest_until_deps_visible",
            "hide_quest_until_deps_complete", "hide_text_until_complete",
        ):
            self.assertIn(f"{key}: false", self.text)
        positions = [(_first(q.chunk, r'x:\s*(-?[\d.]+)d'),
                      _first(q.chunk, r'y:\s*(-?[\d.]+)d')) for q in self.quests]
        self.assertEqual(len(positions), len(set(positions)))

    def test_timing_and_rest_text_match_target_config(self):
        configs = REPO_ROOT / "server/config-overrides"
        with (configs / "betterdays-common.toml").open("rb") as fh:
            days = tomllib.load(fh)
        with (configs / "sereneseasons/seasons.toml").open("rb") as fh:
            seasons = tomllib.load(fh)
        with (configs / "newhaven_core-common.toml").open("rb") as fh:
            core = tomllib.load(fh)
        self.assertEqual(days["time"]["speedMethod"], "MINUTES")
        self.assertFalse(days["time"]["enableInterpolatedTime"])
        self.assertFalse(days["sleep"]["enableSleepFeature"])
        day, night = (days["time"][key] for key in ("daySpeedMinutes", "nightSpeedMinutes"))
        self.assertIn(f"{day:g} real minutes of day and {night:g} of night", self.text)
        self.assertIn(f"{day + night:g} minutes", self.text)
        sub = seasons["time_settings"]["sub_season_duration"]
        self.assertEqual(seasons["time_settings"]["day_duration"], 24000)
        self.assertIn(f"{sub * 3} in-game days", self.text)
        self.assertIn(f"stretches of {sub} days", self.text)
        self.assertIn(f"year is {sub * 12} days", self.text)
        self.assertIn(f"{sub * 3 * (day + night) / 60:g} real hours per season", self.text)
        self.assertIn(f"{sub * 12 * (day + night) / 60:g} per year", self.text)
        self.assertFalse(seasons["time_settings"]["progress_season_while_offline"])
        self.assertTrue(core["hibernation"]["enabled"])
        self.assertTrue(core["rest"]["enabled"])
        self.assertIn(f'{core["rest"]["well_rested_seconds"]} seconds of Regeneration I', self.text)
        rest_events = (REPO_ROOT / "mods/newhaven-core/src/main/java/com/newhaven/core/RestEvents.java").read_text()
        rest_math = (REPO_ROOT / "mods/newhaven-core/src/main/java/com/newhaven/core/RestMath.java").read_text()
        self.assertIn("MobEffects.REGENERATION, duration, 0", rest_events)
        self.assertIn("PLAYER_LAST_RESTED) == today", rest_events)
        self.assertIn("NIGHT_START = 12542L", rest_math)
        self.assertIn("NIGHT_END = 23458L", rest_math)

    def test_waypoint_instructions_include_actual_controls_and_rebind_fallback(self):
        for text in ("B for Xaero's New Waypoint", "Confirm", "U opens", "M opens", "Key Binds"):
            self.assertIn(text, self.text)

    def test_merge_claims_mixin_registered_in_server_section(self):
        """TeamDataMergeClaimsMixin must appear in the FTB mixin config server list.
        If the entry is missing, the persistence fix does not apply at runtime."""
        import json
        mixin_cfg = (REPO_ROOT /
                     "mods/newhaven-core/src/main/resources/newhaven_core.ftbquests.mixins.json")
        cfg = json.loads(mixin_cfg.read_text())
        self.assertIn("TeamDataMergeClaimsMixin", cfg.get("server", []),
                      "TeamDataMergeClaimsMixin must be registered in the server section "
                      "of newhaven_core.ftbquests.mixins.json so the persistence fix applies")
        mixin_src = (REPO_ROOT /
                     "mods/newhaven-core/src/main/java/com/newhaven/core/mixin/ftbquests"
                     "/TeamDataMergeClaimsMixin.java")
        self.assertTrue(mixin_src.exists(), "TeamDataMergeClaimsMixin.java must exist")
        src = mixin_src.read_text()
        self.assertIn("mergeClaimedRewards", src, "mixin must target mergeClaimedRewards")
        self.assertIn("markDirty", src, "mixin must call markDirty after the merge")

    def test_firsts_exclusion_policy_covers_onboarding_and_guide_chapters(self):
        """QuestFirstsPolicy must include getting_settled and field_guide so neither chapter
        produces server-first ledger entries or displays 'first' badges in the quest UI."""
        policy_src = (REPO_ROOT /
                      "mods/newhaven-core/src/main/java/com/newhaven/core/quests"
                      "/QuestFirstsPolicy.java").read_text()
        self.assertIn('"getting_settled"', policy_src,
                      "getting_settled must be in the exclusion policy")
        self.assertIn('"field_guide"', policy_src,
                      "field_guide must be in the exclusion policy")

    def test_view_quest_panel_mixin_suppresses_firsts_label_for_excluded_chapters(self):
        """ViewQuestPanelMixin must check QuestFirstsPolicy before adding the server-first line,
        so onboarding quests never show 'Server first not yet claimed' in the quest UI."""
        mixin_src = (REPO_ROOT /
                     "mods/newhaven-core/src/main/java/com/newhaven/core/mixin/ftbquests"
                     "/ViewQuestPanelMixin.java").read_text()
        self.assertIn("QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES", mixin_src,
                      "ViewQuestPanelMixin must check the exclusion policy before adding the label")
        self.assertIn("getChapter().getFilename()", mixin_src,
                      "ViewQuestPanelMixin must read the chapter filename for the exclusion check")

    def test_whisper_color_mixin_applies_only_to_msg_command_types(self):
        """ServerChatWhisperColorMixin must guard on MSG_COMMAND chat types so public chat and
        third-party players are not affected.  Whispers must never go via broadcastChatMessage."""
        mixin_src = (REPO_ROOT /
                     "mods/newhaven-core/src/main/java/com/newhaven/core/mixin"
                     "/ServerChatWhisperColorMixin.java").read_text()
        self.assertIn("MSG_COMMAND_INCOMING", mixin_src)
        self.assertIn("MSG_COMMAND_OUTGOING", mixin_src)
        # The mixin method target must be sendChatMessage, not broadcastChatMessage.
        self.assertIn('method = "sendChatMessage"', mixin_src,
                      "mixin must target sendChatMessage to keep whispers private")


# --- companion chapter (pet Whistle / Home Marker) ------------------------------


COMPANIONS = QUESTS_DIR / "companions.snbt"


class CompanionsChapterTest(unittest.TestCase):
    def setUp(self):
        self.path = COMPANIONS
        self.text = self.path.read_text(encoding="utf-8")
        self.quests = _quests(self.path)

    def test_three_companion_quests_with_real_triggers(self):
        self.assertEqual(len(self.quests), 3)
        tame, whistle, home = self.quests
        self.assertEqual(tame.id, "40000101")
        self.assertEqual(tame.task_types, ["ftbquests:advancement"])
        self.assertIn("tame_an_animal", tame.chunk)
        self.assertEqual(whistle.id, "40000102")
        self.assertEqual(whistle.task_types, ["ftbquests:item"])
        self.assertIn("gooddog:pet_whistle", whistle.chunk)
        self.assertIn("consume_items: false", whistle.chunk)
        self.assertEqual(home.id, "40000103")
        self.assertEqual(home.task_types, ["ftbquests:item"])
        self.assertIn("gooddog:home_marker", home.chunk)
        self.assertIn("consume_items: false", home.chunk)

    def test_no_dependencies_between_companion_quests(self):
        for q in self.quests:
            self.assertEqual(q.dependencies, [], "companion quests must be visible without prerequisites")

    def test_chapter_is_excluded_from_firsts_policy(self):
        policy_src = (REPO_ROOT / "mods/newhaven-core/src/main/java/com/newhaven/core/quests"
                      "/QuestFirstsPolicy.java").read_text()
        self.assertIn('"companions"', policy_src,
                      "companions chapter must be in the exclusion policy")


# --- field guide reference pages -----------------------------------------------


FIELD_GUIDE = QUESTS_DIR / "field_guide.snbt"

FIELD_GUIDE_QUESTS = [
    ("30000101", "The Field Guide"),
    ("30000102", "Life Here"),
    ("30000103", "Crops and Seasons"),
    ("30000104", "Farm Animals"),
    ("30000105", "Companions"),
]


class FieldGuideTest(unittest.TestCase):
    def setUp(self):
        self.path = FIELD_GUIDE
        self.text = self.path.read_text(encoding="utf-8")
        self.quests = _quests(self.path)
        self.by_id = {q.id: q for q in self.quests}

    def test_five_entries_with_stable_ids_and_titles(self):
        self.assertEqual(
            [(q.id, q.title) for q in self.quests],
            FIELD_GUIDE_QUESTS,
        )

    def test_all_entries_are_taskless_reference_pages_with_no_deps_and_no_rewards(self):
        """Field guide pages have no tasks (auto-complete, pure reference) and no rewards/deps."""
        for q in self.quests:
            self.assertEqual(q.task_types, [], f"{q.id} must have no tasks (taskless reference page)")
            self.assertEqual(q.dependencies, [], f"{q.id} must have no dependencies")
            self.assertEqual(q.reward_chunks, [], f"{q.id} must carry no rewards")
        self.assertNotRegex(self.text, r'(?m)^\s*(?:repeatable|invisible|always_invisible):\s*true')
        self.assertNotRegex(self.text, r'(?m)^\s*(?:command|advancement|consume_items):')

    def test_guide_is_always_visible(self):
        self.assertIn('group: ""', self.text)
        for key in (
            "hide_quest_details_until_startable", "hide_quest_until_deps_visible",
            "hide_quest_until_deps_complete", "hide_text_until_complete",
        ):
            self.assertIn(f"{key}: false", self.text)

    def test_all_entries_have_distinct_positions(self):
        positions = [(_first(q.chunk, r'x:\s*(-?[\d.]+)d'),
                      _first(q.chunk, r'y:\s*(-?[\d.]+)d')) for q in self.quests]
        self.assertEqual(len(positions), len(set(positions)), "two quests share a position")

    def test_no_ampersand_space_in_text(self):
        """FTB Library errors on '& ' in any text field — covers titles, subtitles, descriptions."""
        self.assertNotRegex(self.text, r"& ", "field_guide.snbt contains '& ' which FTB renders as red error")

    def test_crop_seasons_match_season_tags(self):
        """Key crop-season facts in the guide must match the actual Serene Seasons block tag files."""
        tags_dir = REPO_ROOT / "pack/datapacks/newhaven-crops-v1/data/sereneseasons/tags/block"
        import json

        def ids(season: str) -> set[str]:
            path = tags_dir / f"{season}_crops.json"
            if not path.exists():
                return set()
            data = json.loads(path.read_text(encoding="utf-8"))
            # Return full "namespace:path" IDs for precise checking
            return {(v["id"] if isinstance(v, dict) else v) for v in data.get("values", [])}

        spring = ids("spring")
        summer = ids("summer")
        autumn = ids("autumn")
        winter = ids("winter")

        crops_text = self.by_id["30000103"].chunk

        # Year-round growers: present in all four seasons (block IDs use plural forms)
        for block_id, display in (("minecraft:carrots", "carrot"), ("minecraft:beetroots", "beetroot")):
            self.assertIn(block_id, spring, f"{block_id} missing from spring tag")
            self.assertIn(block_id, summer, f"{block_id} missing from summer tag")
            self.assertIn(block_id, autumn, f"{block_id} missing from autumn tag")
            self.assertIn(block_id, winter, f"{block_id} missing from winter tag")
            self.assertIn(display, crops_text, f"guide must mention {display}")

        # Spring and summer but not autumn/winter
        for block_id, display in (("minecraft:wheat", "wheat"), ("farmersdelight:onions", "onion")):
            self.assertIn(block_id, spring, f"{block_id} missing from spring tag")
            self.assertIn(block_id, summer, f"{block_id} missing from summer tag")
            self.assertNotIn(block_id, autumn, f"{block_id} should not be in autumn tag")
            self.assertNotIn(block_id, winter, f"{block_id} should not be in winter tag")
            self.assertIn(display, crops_text, f"guide must mention {display}")

        # Winter-capable crop (cabbage grows spring, autumn, and winter — NOT summer)
        self.assertIn("farmersdelight:cabbages", spring, "cabbage must be in spring tag")
        self.assertNotIn("farmersdelight:cabbages", summer, "cabbage must not be in summer tag")
        self.assertIn("farmersdelight:cabbages", autumn, "cabbage must be in autumn tag")
        self.assertIn("farmersdelight:cabbages", winter, "cabbage must be in winter tag")
        self.assertIn("cabbage", crops_text)
        self.assertIn("winter", crops_text.lower())

        # Summer-only crops (farmersdelight block IDs)
        for block_id, display in (
            ("farmersdelight:tomatoes", "tomato"),
            ("farmersdelight:rice", "rice"),
        ):
            self.assertNotIn(block_id, spring, f"{block_id} must not be in spring tag")
            self.assertIn(block_id, summer, f"{block_id} must be in summer tag")
            self.assertNotIn(block_id, autumn, f"{block_id} must not be in autumn tag")
            self.assertNotIn(block_id, winter, f"{block_id} must not be in winter tag")
            self.assertIn(display, crops_text, f"guide must mention {display}")

    def test_animal_timings_match_tempo_config(self):
        """Animal timing claims in the guide must be consistent with Tempo's configured multipliers."""
        import tomllib
        with (REPO_ROOT / "server/config-overrides/tempo-common.toml").open("rb") as fh:
            tempo = tomllib.load(fh)

        growth_mult = tempo["animals"]["baby_growth"]["default_multiplier"]
        breed_mult = tempo["animals"]["breed_cooldown"]["default_multiplier"]
        # milking section may not be present in override (uses code default of 12000)
        milk_ticks = tempo.get("animals", {}).get("milking", {}).get("default_ticks", 12000.0)

        animals_text = self.by_id["30000104"].chunk

        # Verify multipliers are consistent with ~2 in-game weeks claim (14 days)
        vanilla_growth_minutes = 20.0
        vanilla_breed_minutes = 5.0
        day_minutes = 30.0
        growth_days = (vanilla_growth_minutes / growth_mult) / day_minutes
        breed_days = (vanilla_breed_minutes / breed_mult) / day_minutes
        self.assertAlmostEqual(growth_days, 14.0, delta=1.0,
                               msg=f"growth multiplier {growth_mult} implies {growth_days:.1f} days, not ~14")
        self.assertAlmostEqual(breed_days, 14.0, delta=1.0,
                               msg=f"breed multiplier {breed_mult} implies {breed_days:.1f} days, not ~14")

        # Guide must say ~2 in-game weeks (14 days)
        self.assertIn("2 in-game weeks", animals_text)
        self.assertIn("14 days", animals_text)

        # Milk cooldown: 12000 ticks = half-day (24000 ticks/day); guide must describe as cooldown not quota
        self.assertEqual(milk_ticks, 12000.0, "milk cooldown must be 12000 day-clock ticks")
        self.assertIn("12000", animals_text, "guide must cite the 12000-tick cooldown explicitly")
        self.assertIn("half-day", animals_text, "guide must describe milk as a per-animal cooldown")

    def test_companion_facts_match_current_commands(self):
        """Companion page must reflect the Pet Whistle UX and current command set (PR211+)."""
        help_src = (REPO_ROOT / "mods/newhaven-core/src/main/java/com/newhaven/core/HelpEntries.java").read_text()
        pets_text = self.by_id["30000105"].chunk

        # Pet commands use items not chat commands — root /help stays compact (4 entries only).
        self.assertNotIn("/gooddog", help_src, "/gooddog must not appear in compact root help")
        self.assertNotIn("/scout", help_src, "/scout must not appear in compact root help")

        # Field guide must describe Pet Whistle as the primary companion control.
        self.assertIn("Pet Whistle", pets_text, "companion page must mention Pet Whistle")
        # Three-species shared cap.
        self.assertIn("wolves, cats", pets_text, "companion page must describe wolves+cats+birds in cap")
        # Gooddog dismiss command (op-only since PR211 but still the dismiss path).
        self.assertIn("/gooddog dismiss confirm", pets_text, "companion page must document wolf dismiss command")


# --- engineering rail spine ---------------------------------------------------


class RailSpineTest(unittest.TestCase):
    def setUp(self):
        self.quests = _quests(ENGINEERING)
        self.by_id = {q.id: q for q in self.quests}
        self.order = [q.id for q in self.quests]

    def test_chapter_is_the_twelve_stage_spine(self):
        ids = [q.id for q in self.quests]
        self.assertEqual(ids, [qid for qid, _ in RAIL_SPINE], "quest ids/order changed")
        for qid, title in RAIL_SPINE:
            self.assertEqual(self.by_id[qid].title, title, f"{qid} title drifted")

    def test_replacement_spine_does_not_reuse_retired_quest_ids(self):
        retired = {f"0000004{i:x}" for i in range(7)}
        self.assertTrue(retired.isdisjoint(self.by_id), "new milestones must not inherit old progress")

    def test_dependency_chain_is_linear(self):
        self.assertEqual(self.by_id["00000060"].dependencies, [], "root must have no deps")
        for prev, cur in zip(self.order, self.order[1:]):
            self.assertEqual(
                self.by_id[cur].dependencies,
                [prev],
                f"{cur} should depend only on {prev}",
            )

    def test_build_and_route_milestones_use_honest_checkmarks(self):
        for qid in CHECKMARK_QUESTS:
            q = self.by_id[qid]
            self.assertEqual(q.task_types, ["checkmark"], f"{qid} must be a checkmark")

    def test_only_welcome_bread_grant_exists(self):
        """Only the welcome quest (20000101) carries a reward; exactly 4 bread, ID 20002101."""
        WELCOME_QUEST = "20000101"
        WELCOME_REWARD_ID = "20002101"
        WELCOME_ITEM = "minecraft:bread"
        WELCOME_COUNT = 4

        for path in _all_chapter_files():
            for quest in _quests(path):
                if quest.id == WELCOME_QUEST:
                    self.assertEqual(len(quest.reward_chunks), 1,
                                     "welcome quest must have exactly one reward block")
                    r = quest.reward_chunks[0]
                    self.assertIn(f'id: "{WELCOME_REWARD_ID}"', r,
                                  "welcome reward must use the stable ID 20002101")
                    self.assertIn(f'item: "{WELCOME_ITEM}"', r,
                                  "welcome reward must be bread")
                    self.assertIn(f'count: {WELCOME_COUNT}', r,
                                  "welcome reward must be exactly 4 bread")
                else:
                    self.assertEqual(quest.reward_chunks, [],
                                     f"{path.name}: {quest.id} must not grant rewards")

        definitions = QUESTS_DIR.parent
        for path in definitions.rglob("*.snbt"):
            text = path.read_text(encoding="utf-8")
            if path.name == "getting_settled.snbt":
                # Only the approved welcome reward block is permitted; no command/loot grants.
                self.assertNotRegex(text, r'(?m)^\s*(?:command|loot_size|emergency_items)\s*:',
                                    str(path))
            else:
                self.assertNotRegex(text, r'(?m)^\s*(?:rewards|command|loot_size|emergency_items)\s*:',
                                    str(path))
        self.assertFalse(list((definitions / "reward_tables").glob("*.snbt")))
        defaults = (definitions / "data.snbt").read_text(encoding="utf-8")
        self.assertIn('default_autoclaim_rewards: "disabled"', defaults)
        self.assertIn('drop_loot_crates: false', defaults)

    def test_chapter_has_no_unsupported_team_scope_keys(self):
        text = ENGINEERING.read_text(encoding="utf-8")
        self.assertNotIn("team_data_only", text)
        self.assertNotIn("default_reward_team", text)

    def test_rail_is_not_gated_behind_slice_and_dice(self):
        text = ENGINEERING.read_text(encoding="utf-8").lower()
        self.assertNotIn("sliceanddice", text, "rail must not depend on Slice & Dice")

    def test_realistic_fuel_is_taught(self):
        train = self.by_id["00000065"].chunk.lower()
        self.assertIn("fuel", train, "first-train quest must teach fuel")
        self.assertIn("blaze", train, "first-train quest should name blaze cake / burner")


# --- Create config + recipe contracts -----------------------------------------


class CreateContractTest(unittest.TestCase):
    def test_max_track_placement_length_is_64(self):
        with CREATE_SERVER_TOML.open("rb") as fh:
            cfg = tomllib.load(fh)
        self.assertEqual(cfg["trains"]["maxTrackPlacementLength"], 64)

    def test_track_recipe_inherits_create_stock(self):
        # Installed Create 6.0.10: sleeper + two iron/zinc nugget deploys + press,
        # result create:track with omitted count (= 1). Inherit, do not duplicate.
        self.assertFalse(TRACK_RECIPE.exists())
        self.assertEqual(list((REPO_ROOT / "pack/datapacks").glob(
            "*/data/create/recipe/sequenced_assembly/track.json"
        )), [])


# --- delivery parity: FTB mods + quest source reach both environments ---------


def _significant(path: Path) -> str:
    """Compose text minus full-line and trailing comments (what the game sees)."""
    out = []
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = re.sub(r"\s+#.*$", "", raw.rstrip())
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        out.append(line)
    return "\n".join(out)


class DeliveryParityTest(unittest.TestCase):
    def test_beta_definition_sync_removes_stale_grants_and_preserves_saves(self):
        """Exercise the real stopped-runtime sync against stale copy fixtures."""
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            runtime = root / "server/beta/data"
            definitions = runtime / "config/ftbquests/quests"
            overlay = runtime / "world/datapacks/zz_newhaven_create_tweaks"
            fixtures = {
                definitions / "chapters/retired.snbt": '{quests: [{rewards: [{type: "xp" xp: 50}]}]}',
                definitions / "chapters/engineering.snbt": '{quests: [{rewards: [{type: "command" command: "give @s diamond"}]}]}',
                definitions / "reward_tables/stale.snbt": '{rewards: [{type: "item" item: "minecraft:diamond"}]}',
                definitions / "data.snbt": '{default_autoclaim_rewards: "enabled" drop_loot_crates: true}',
                overlay / "data/create/recipe/sequenced_assembly/track.json": '{"results": [{"id": "create:track", "count": 4}]}',
            }
            preserved = {
                runtime / "world/ftbquests/team.snbt": b'quest progress and claimed rewards',
                runtime / "world/ftbteams/team.snbt": b'team membership',
                runtime / "world/data/newhaven_quest_firsts.dat": b'server-first history',
                runtime / "world/playerdata/player.dat": b'inventory and XP',
                runtime / "world/datapacks/operator/pack.mcmeta": b'operator pack',
            }
            for path, text in fixtures.items():
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text)
            for path, data in preserved.items():
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(data)
            script = BETA_DEPLOY.read_text()
            block = script[script.index('create_tweaks_src='):script.index('# Hearthfolk')]
            subprocess.run([
                'bash', '-euc',
                'REPO_ROOT_DEFAULT="$1"; NH_BETA_ROOT="$2"; '
                'die() { exit 1; }; log() { :; }; ' + block,
                'sync-test', str(REPO_ROOT), str(root),
            ], check=True, capture_output=True, text=True)
            for source, target in (
                (QUESTS_DIR.parent, definitions),
                (REPO_ROOT / "pack/datapacks/zz_newhaven_create_tweaks", overlay),
            ):
                def snapshot(tree):
                    return {p.relative_to(tree): p.read_bytes() for p in tree.rglob('*') if p.is_file()}
                self.assertEqual(snapshot(source), snapshot(target))
            for path, data in preserved.items():
                self.assertEqual(path.read_bytes(), data, f"save changed: {path}")

    def test_ftb_jars_active_in_both_composes(self):
        for compose in (PROD_COMPOSE, BETA_COMPOSE):
            text = _significant(compose)
            self.assertRegex(text, r"(?m)^\s*MODS:\s*\|", f"{compose.name}: MODS block not active")
            for jar in FTB_JARS:
                self.assertIn(jar, text, f"{compose.name}: {jar} not delivered")

    def test_quest_source_mounted_into_both_composes(self):
        for compose in (PROD_COMPOSE, BETA_COMPOSE):
            text = _significant(compose)
            self.assertRegex(
                text,
                r"pack/config/ftbquests:/config/ftbquests:ro",
                f"{compose.name}: tracked quest source is not mounted",
            )

    def test_deploys_delete_retired_chapters_from_runtime_copy(self):
        cases = (
            (
                BETA_DEPLOY,
                '$REPO_ROOT_DEFAULT/pack/config/ftbquests/quests',
                '$NH_BETA_ROOT/server/beta/data/config/ftbquests/quests',
            ),
            (
                PROD_DEPLOY,
                '$NH_PROD_ROOT/pack/config/ftbquests/quests/chapters',
                '$NH_PROD_ROOT/server/data/config/ftbquests/quests/chapters',
            ),
        )
        for script, source, destination in cases:
            with self.subTest(script=script.name):
                text = script.read_text(encoding="utf-8")
                prefix = "quest_definitions" if script == BETA_DEPLOY else "quest_chapters"
                block = text[text.index(f'{prefix}_src=') : text.index('# Hearthfolk')]
                self.assertIn(f'{prefix}_src="{source}"', block)
                self.assertIn(f'{prefix}_dst="{destination}"', block)
                self.assertIn(f'rsync -a --delete "${prefix}_src/" "${prefix}_dst/"', block)
                self.assertLess(text.index('nh_handoff_phase "runtime-swap"'), text.index(block))
                self.assertLess(text.index(block), text.index("nh_start"))

    def test_prod_workflow_ships_authored_quest_source(self):
        workflow = PROD_WORKFLOW.read_text(encoding="utf-8")
        self.assertIn(
            "for tree in server/config-overrides pack/config pack/datapacks; do",
            workflow,
        )

    def test_client_pack_ships_the_ftb_stack_from_compose(self):
        """The client generator must raw-host the same FTB jars the server runs."""
        script = GEN_CLIENT_PACK.read_text(encoding="utf-8")
        self.assertIn(
            "forgecdn", script,
            "gen-client-pack.sh must pull the FTB CDN jars for the client",
        )
        # The generator lifts the URLs off $COMPOSE; the three FTB jars must be
        # discoverable there by that same pattern (prod compose is the default).
        found = set(FTB_URL_RE.findall(PROD_COMPOSE.read_text(encoding="utf-8")))
        self.assertGreaterEqual(
            len(found), 3, f"client generator would find only {len(found)} FTB jars in compose"
        )
        for jar in FTB_JARS:
            self.assertTrue(any(u.endswith(jar) for u in found), f"{jar} not client-shippable")

    def test_modlist_pins_the_ftb_stack(self):
        text = MODLIST.read_text(encoding="utf-8")
        for name, version in (
            ("FTB Quests", "2101.1.27"),
            ("FTB Library", "2101.1.32"),
            ("FTB Teams", "2101.1.10"),
        ):
            row = re.search(rf"\|\s*{re.escape(name)}\s*\|\s*([^|]+?)\s*\|", text)
            self.assertIsNotNone(row, f"{name} missing from docs/modlist.md")
            self.assertEqual(row.group(1), version, f"{name} version stale in docs/modlist.md")


if __name__ == "__main__":
    unittest.main()
