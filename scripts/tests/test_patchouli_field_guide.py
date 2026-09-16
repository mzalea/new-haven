"""Structural and content tests for the New Haven Field Guide Patchouli book.

The book DEFINITION (book.json + categories/entries) ships inside the newhaven-core
MOD JAR, not a datapack. Patchouli's BookRegistry.init only scans mod jars for
data/<modid>/patchouli_books (never runtime datapacks), and book CONTENT is client-only
and is NOT synced from the server — so a datapack-only book fails with "Invalid book"
on a remote client. Shipping it in the both-sided newhaven-core jar registers it as
newhaven_core:field_guide on both sides and delivers the content to clients via packwiz.
Per Patchouli 1.20+, a book declared in /data/ MUST set use_resource_pack: true and keep
its content under /assets/<modid>/patchouli_books/<book>/en_us/{categories,entries}.

Only the crafting RECIPE remains a server datapack (recipes ARE synced to clients).

Covers:
- Mod-jar book structure (book.json in data/, content in assets/, use_resource_pack)
- JSON validity of every file
- Required fields per Patchouli schema
- Category and entry set completeness
- Content contracts: crop seasons vs block tags, animal timings vs Tempo config,
  companion facts vs current HelpEntries/PetWhistleEvents
- Pack integration: patchouli in both compose files + client packwiz

Run:
    python3 -m unittest scripts.tests.test_patchouli_field_guide -v
"""

import json
import re
import tomllib
import unittest
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
# The recipe datapack (server-side; recipes sync to clients).
GUIDE_DATAPACK = REPO_ROOT / "pack/datapacks/newhaven_field_guide"
RECIPE_DIR = GUIDE_DATAPACK / "data/newhaven/recipe"
# The book definition ships in the newhaven-core mod jar's resources. Namespace MUST
# equal the mod id (newhaven_core) — Patchouli derives the book id from the mod id.
CORE_RESOURCES = REPO_ROOT / "mods/newhaven-core/src/main/resources"
BOOK_JSON = CORE_RESOURCES / "data/newhaven_core/patchouli_books/field_guide/book.json"
BOOK_CONTENT_ROOT = CORE_RESOURCES / "assets/newhaven_core/patchouli_books/field_guide"
CATEGORIES_DIR = BOOK_CONTENT_ROOT / "en_us/categories"
ENTRIES_DIR = BOOK_CONTENT_ROOT / "en_us/entries"
GEN_CLIENT_PACK = REPO_ROOT / "scripts/gen-client-pack.sh"
PROD_COMPOSE = REPO_ROOT / "server/compose.yml"
BETA_COMPOSE = REPO_ROOT / "server/beta/compose.yml"

EXPECTED_CATEGORIES = {
    "first_arrival", "crops_and_seasons", "farm_animals", "companions", "the_rails"
}

EXPECTED_ENTRIES = {
    "first_arrival": {"commands", "rest_and_calendar"},
    "crops_and_seasons": {"crop_seasons", "growth_timing"},
    "farm_animals": {"breeding", "produce"},
    "companions": {"dogs", "birds"},
    "the_rails": {"first_train"},
}

# Modrinth project ID (the book page/spotlight prefix). NOT a version pin — see below.
PATCHOULI_MODRINTH_ID = "nU0bVIaL"
# Version ID for patchouli 1.21.1-93-neoforge. MODRINTH_PROJECTS pins by version ID.
PATCHOULI_VERSION_ID = "BIogJv2D"


class PackMcmetaTest(unittest.TestCase):
    def test_pack_mcmeta_is_valid_json(self):
        # The recipe datapack still carries a pack.mcmeta; the book def no longer does
        # (it lives in the mod jar).
        data = json.loads((GUIDE_DATAPACK / "pack.mcmeta").read_text())
        self.assertIn("pack", data)
        self.assertIn("pack_format", data["pack"])
        self.assertEqual(data["pack"]["pack_format"], 48, "pack_format must be 48 for NeoForge 1.21.1")

    def test_book_ships_in_mod_jar_not_datapack(self):
        # book.json under the mod's data/, content under the mod's assets/ — the only
        # layout Patchouli's BookRegistry scans and that reaches remote clients.
        self.assertTrue(BOOK_JSON.exists(),
                        "book.json must live in newhaven-core's data/newhaven_core/patchouli_books")
        self.assertTrue(CATEGORIES_DIR.is_dir(),
                        "categories must live in newhaven-core's assets/.../en_us/categories")
        self.assertTrue(ENTRIES_DIR.is_dir(),
                        "entries must live in newhaven-core's assets/.../en_us/entries")

    def test_book_def_not_left_in_datapack(self):
        # A stale datapack copy would be dead weight (never loaded) and misleading.
        stale = GUIDE_DATAPACK / "data/newhaven/patchouli_books"
        self.assertFalse(stale.exists(),
                         "book def must NOT remain in the datapack; it moved to the mod jar")


class BookJsonTest(unittest.TestCase):
    def setUp(self):
        self.book = json.loads(BOOK_JSON.read_text())

    def test_required_fields_present(self):
        for field in ("name", "landing_text"):
            self.assertIn(field, self.book, f"book.json must have '{field}'")

    def test_use_resource_pack_is_true(self):
        # Patchouli 1.20+: a book declared in /data/ MUST set use_resource_pack: true so its
        # content loads from /assets/. Without it the book fails to render ("Invalid book").
        self.assertTrue(self.book.get("use_resource_pack", False),
                        "book.json must set use_resource_pack: true (book is declared in /data/)")

    def test_name_is_new_haven_field_guide(self):
        self.assertEqual(self.book["name"], "New Haven Field Guide")

    def test_no_forced_progression(self):
        self.assertFalse(self.book.get("show_progress", False),
                         "show_progress must be false — guide is reference, not progression")

    def test_crafting_recipe_references_our_datapack(self):
        recipe = self.book.get("crafting_recipe", "")
        self.assertIn("newhaven", recipe,
                      "crafting_recipe must reference the newhaven namespace recipe")

    def test_landing_text_is_non_empty(self):
        self.assertGreater(len(self.book.get("landing_text", "")), 20,
                           "landing_text must be a meaningful description")


class CategoriesTest(unittest.TestCase):
    def _all_categories(self):
        return {p.stem for p in CATEGORIES_DIR.glob("*.json")}

    def test_all_expected_categories_exist(self):
        found = self._all_categories()
        self.assertEqual(found, EXPECTED_CATEGORIES,
                         f"categories mismatch. Extra: {found - EXPECTED_CATEGORIES}, "
                         f"missing: {EXPECTED_CATEGORIES - found}")

    def test_every_category_is_valid_json(self):
        for p in CATEGORIES_DIR.glob("*.json"):
            with self.subTest(category=p.stem):
                data = json.loads(p.read_text())
                for field in ("name", "description", "icon"):
                    self.assertIn(field, data, f"{p.stem}: missing '{field}'")

    def test_categories_have_unique_sortnum(self):
        sortnums = []
        for p in sorted(CATEGORIES_DIR.glob("*.json")):
            data = json.loads(p.read_text())
            sortnums.append((p.stem, data.get("sortnum", 0)))
        nums = [n for _, n in sortnums]
        self.assertEqual(len(nums), len(set(nums)), f"duplicate sortnum values: {sortnums}")

    def test_category_icons_are_non_empty(self):
        for p in CATEGORIES_DIR.glob("*.json"):
            data = json.loads(p.read_text())
            self.assertGreater(len(data.get("icon", "")), 0, f"{p.stem}: icon must be non-empty")


class EntriesTest(unittest.TestCase):
    def test_all_expected_entries_exist(self):
        for category, entry_names in EXPECTED_ENTRIES.items():
            cat_dir = ENTRIES_DIR / category
            self.assertTrue(cat_dir.is_dir(), f"entries dir missing for category {category}")
            found = {p.stem for p in cat_dir.glob("*.json")}
            self.assertEqual(found, entry_names,
                             f"{category}: entry mismatch. Extra: {found - entry_names}, "
                             f"missing: {entry_names - found}")

    def test_every_entry_is_valid_json_with_required_fields(self):
        for cat_dir in ENTRIES_DIR.iterdir():
            if not cat_dir.is_dir():
                continue
            for p in cat_dir.glob("*.json"):
                with self.subTest(entry=f"{cat_dir.name}/{p.stem}"):
                    data = json.loads(p.read_text())
                    for field in ("name", "category", "icon", "pages"):
                        self.assertIn(field, data, f"{p.stem}: missing '{field}'")
                    self.assertIsInstance(data["pages"], list, f"{p.stem}: pages must be a list")
                    self.assertGreater(len(data["pages"]), 0, f"{p.stem}: pages must be non-empty")

    def test_every_entry_category_refs_matches_known_category(self):
        for cat_dir in ENTRIES_DIR.iterdir():
            if not cat_dir.is_dir():
                continue
            for p in cat_dir.glob("*.json"):
                data = json.loads(p.read_text())
                cat_ref = data.get("category", "")
                # category format: "newhaven_core:field_guide/<category_id>" — namespace MUST
                # equal the mod id, since Patchouli registers the book as newhaven_core:field_guide.
                self.assertTrue(
                    cat_ref.startswith("newhaven_core:field_guide/"),
                    f"{p.stem}: category must be 'newhaven_core:field_guide/<id>', got '{cat_ref}'",
                )
                cat_id = cat_ref.split("/")[-1]
                self.assertIn(cat_id, EXPECTED_CATEGORIES,
                              f"{p.stem}: category '{cat_id}' not in known categories")

    def test_every_page_has_a_type(self):
        for cat_dir in ENTRIES_DIR.iterdir():
            if not cat_dir.is_dir():
                continue
            for p in cat_dir.glob("*.json"):
                data = json.loads(p.read_text())
                for i, page in enumerate(data.get("pages", [])):
                    self.assertIn("type", page, f"{p.stem} page {i}: missing 'type'")
                    self.assertIn("patchouli:", page["type"],
                                  f"{p.stem} page {i}: type must use patchouli: prefix")

    def test_read_by_default_set_on_all_entries(self):
        """All entries are reference material — they must be readable without unlocking."""
        for cat_dir in ENTRIES_DIR.iterdir():
            if not cat_dir.is_dir():
                continue
            for p in cat_dir.glob("*.json"):
                data = json.loads(p.read_text())
                self.assertTrue(
                    data.get("read_by_default", False),
                    f"{p.stem}: read_by_default must be true for reference entries",
                )

    def test_no_entry_has_a_trigger_or_advancement(self):
        """Field guide is a pure reference: no triggers, no advancements gating pages."""
        for cat_dir in ENTRIES_DIR.iterdir():
            if not cat_dir.is_dir():
                continue
            for p in cat_dir.glob("*.json"):
                data = json.loads(p.read_text())
                for field in ("trigger", "advancement", "flag"):
                    self.assertNotIn(field, data,
                                     f"{p.stem}: field guide entry must not have '{field}'")


class RecipeTest(unittest.TestCase):
    def test_recipe_file_exists_and_is_valid_json(self):
        recipe_path = RECIPE_DIR / "field_guide_book.json"
        self.assertTrue(recipe_path.exists(), "field_guide_book.json recipe must exist")
        data = json.loads(recipe_path.read_text())
        self.assertIn("type", data)
        self.assertIn("result", data)

    def test_recipe_output_is_patchouli_guide_book(self):
        recipe_path = RECIPE_DIR / "field_guide_book.json"
        data = json.loads(recipe_path.read_text())
        result = data.get("result", {})
        self.assertEqual(result.get("id"), "patchouli:guide_book",
                         "recipe must output patchouli:guide_book")

    def test_recipe_result_has_book_component(self):
        recipe_path = RECIPE_DIR / "field_guide_book.json"
        data = json.loads(recipe_path.read_text())
        components = data.get("result", {}).get("components", {})
        book_id = components.get("patchouli:book")
        self.assertEqual(book_id, "newhaven_core:field_guide",
                         "recipe result must set patchouli:book to the registered book id "
                         "'newhaven_core:field_guide' (namespace = the newhaven-core mod id)")

    def test_recipe_is_shapeless_with_reasonable_ingredients(self):
        recipe_path = RECIPE_DIR / "field_guide_book.json"
        data = json.loads(recipe_path.read_text())
        self.assertIn(data.get("type"), ("minecraft:crafting_shapeless", "minecraft:crafting_shaped"),
                      "recipe must be a crafting recipe")
        ingredients = data.get("ingredients", [])
        self.assertGreater(len(ingredients), 0, "recipe must have at least one ingredient")
        # Must include a book as an ingredient
        item_ids = [i.get("item", "") for i in ingredients if isinstance(i, dict)]
        self.assertIn("minecraft:book", item_ids, "book must be an ingredient in the guide recipe")


class ContentContractTest(unittest.TestCase):
    """Verify guide text claims match actual server config and code."""

    def _entry_text(self, category: str, entry: str) -> str:
        return (ENTRIES_DIR / category / f"{entry}.json").read_text()

    def test_crop_seasons_match_block_tags(self):
        """Crop season claims in crop_seasons entry must match sereneseasons block tags."""
        tags_dir = REPO_ROOT / "pack/datapacks/newhaven-crops-v1/data/sereneseasons/tags/block"

        def ids(season: str) -> set[str]:
            path = tags_dir / f"{season}_crops.json"
            if not path.exists():
                return set()
            data = json.loads(path.read_text())
            return {(v["id"] if isinstance(v, dict) else v) for v in data.get("values", [])}

        spring, summer, autumn, winter = ids("spring"), ids("summer"), ids("autumn"), ids("winter")
        text = self._entry_text("crops_and_seasons", "crop_seasons")

        # Year-round: carrots and beetroots in all four seasons
        for block_id, display in (("minecraft:carrots", "carrot"), ("minecraft:beetroots", "beetroot")):
            for season_set, season_name in ((spring, "spring"), (summer, "summer"),
                                            (autumn, "autumn"), (winter, "winter")):
                self.assertIn(block_id, season_set, f"{block_id} must be in {season_name} tag")
            self.assertIn(display, text, f"guide must mention {display}")

        # Spring+summer wheat (spring, summer; not autumn, winter)
        self.assertIn("minecraft:wheat", spring)
        self.assertIn("minecraft:wheat", summer)
        self.assertNotIn("minecraft:wheat", autumn)
        self.assertNotIn("minecraft:wheat", winter)
        self.assertIn("wheat", text)

        # Cabbage: spring, autumn, winter — not summer
        self.assertIn("farmersdelight:cabbages", spring)
        self.assertNotIn("farmersdelight:cabbages", summer)
        self.assertIn("farmersdelight:cabbages", autumn)
        self.assertIn("farmersdelight:cabbages", winter)
        self.assertIn("cabbage", text)
        self.assertIn("winter", text.lower())

        # Summer-only crops
        for block_id, display in (("farmersdelight:tomatoes", "tomato"), ("farmersdelight:rice", "rice")):
            self.assertNotIn(block_id, spring)
            self.assertIn(block_id, summer)
            self.assertNotIn(block_id, autumn)
            self.assertNotIn(block_id, winter)
            self.assertIn(display, text)

    def test_animal_timings_match_tempo_config(self):
        """Breeding/maturity claims in breeding entry must match Tempo multipliers."""
        with (REPO_ROOT / "server/config-overrides/tempo-common.toml").open("rb") as fh:
            tempo = tomllib.load(fh)

        growth_mult = tempo["animals"]["baby_growth"]["default_multiplier"]
        breed_mult = tempo["animals"]["breed_cooldown"]["default_multiplier"]

        vanilla_growth_minutes = 20.0
        vanilla_breed_minutes = 5.0
        day_minutes = 30.0
        growth_days = (vanilla_growth_minutes / growth_mult) / day_minutes
        breed_days = (vanilla_breed_minutes / breed_mult) / day_minutes

        self.assertAlmostEqual(growth_days, 14.0, delta=1.0,
                               msg=f"growth mult {growth_mult} => {growth_days:.1f} days, expected ~14")
        self.assertAlmostEqual(breed_days, 14.0, delta=1.0,
                               msg=f"breed mult {breed_mult} => {breed_days:.1f} days, expected ~14")

        text = self._entry_text("farm_animals", "breeding")
        self.assertIn("14 in-game days", text, "guide must cite ~14 days for maturity")

    def test_milk_cooldown_matches_code_default(self):
        """Milk cooldown in produce entry must match the 12000-tick code default."""
        with (REPO_ROOT / "server/config-overrides/tempo-common.toml").open("rb") as fh:
            tempo = tomllib.load(fh)
        milk_ticks = tempo.get("animals", {}).get("milking", {}).get("default_ticks", 12000.0)
        self.assertEqual(milk_ticks, 12000.0, "milk cooldown must be 12000 ticks (code default)")

        text = self._entry_text("farm_animals", "produce")
        self.assertIn("12,000", text, "guide must cite 12,000 day-clock ticks for milk cooldown")
        self.assertIn("half-day", text, "guide must frame milk as a half-day cooldown")
        self.assertIn("per animal", text, "guide must clarify this is a per-animal limit")

    def test_bonemeal_single_stage_claim_matches_config(self):
        """Bonemeal description must match the newhaven_core config (1 stage per use)."""
        with (REPO_ROOT / "server/config-overrides/newhaven_core-common.toml").open("rb") as fh:
            core = tomllib.load(fh)
        self.assertTrue(core["bonemeal"]["partial_growth_enabled"],
                        "partial_growth_enabled must be true")
        self.assertEqual(core["bonemeal"]["crop_stages_per_use"], 1,
                         "crop_stages_per_use must be 1")

        text = self._entry_text("crops_and_seasons", "growth_timing")
        self.assertIn("one growth stage", text,
                      "guide must state bonemeal advances one growth stage per use")

    def test_companion_page_mentions_right_click_control(self):
        """Both companion entries must describe the empty-hand right-click control (Pet Whistle scrapped in #241)."""
        dogs_text = self._entry_text("companions", "dogs")
        birds_text = self._entry_text("companions", "birds")
        self.assertIn("empty hand", dogs_text, "dogs entry must describe the empty-hand right-click control")
        self.assertIn("empty hand", birds_text, "birds entry must describe the empty-hand right-click control")

    def test_companion_pages_do_not_reference_removed_whistle(self):
        """The Pet Whistle item was removed in #241; no companion page may reference it."""
        for cat, entry in (("companions", "dogs"), ("companions", "birds")):
            blob = json.dumps(json.loads((ENTRIES_DIR / cat / f"{entry}.json").read_text()))
            self.assertNotIn("gooddog:pet_whistle", blob,
                             f"{entry}: must not reference the removed gooddog:pet_whistle item")
            self.assertNotIn("Pet Whistle", blob,
                             f"{entry}: must not reference the removed Pet Whistle")

    def test_color_palette_count_matches_chat_colors(self):
        """Commands entry must list every NameColor palette entry (the /color options)."""
        name_color_src = (
            REPO_ROOT / "mods/newhaven-core/src/main/java/com/newhaven/core/NameColor.java"
        ).read_text()
        # Enum constants carry their hex, e.g. ASH(0xA8A093); the lower-case name is the /color key.
        named_colors = [c.lower() for c in re.findall(r"\b([A-Z]+)\(0x[0-9A-Fa-f]{6}\)", name_color_src)]
        self.assertEqual(len(named_colors), 12,
                         f"NameColor must define 12 palette colors, got: {named_colors}")
        self.assertEqual(len(set(named_colors)), 12, "palette color keys must be distinct")

        text = self._entry_text("first_arrival", "commands")
        for color in named_colors:
            self.assertIn(color, text,
                          f"commands entry must list the '{color}' color option")


class PackIntegrationTest(unittest.TestCase):
    """Patchouli mod and field guide datapack must appear in all distribution files."""

    def _compose_text(self, path: Path) -> str:
        return path.read_text()

    def test_patchouli_in_prod_compose_modrinth_projects(self):
        # MODRINTH_PROJECTS pins slug:VERSION_ID (like architectury-api:1IiqEQGl); the client-pack
        # generator resolves the version directly, so a project ID here 404s the Modrinth lookup.
        text = self._compose_text(PROD_COMPOSE)
        self.assertIn(f"patchouli:{PATCHOULI_VERSION_ID}", text,
                      "prod compose must pin patchouli by version ID in MODRINTH_PROJECTS")

    def test_patchouli_in_beta_compose_modrinth_projects(self):
        text = self._compose_text(BETA_COMPOSE)
        self.assertIn(f"patchouli:{PATCHOULI_VERSION_ID}", text,
                      "beta compose must pin patchouli by version ID in MODRINTH_PROJECTS")

    def _active_lines(self, path: Path) -> str:
        """Compose lines the game actually sees (drop blank + full-line comments)."""
        return "\n".join(
            l for l in self._compose_text(path).splitlines()
            if l.strip() and not l.lstrip().startswith("#")
        )

    def test_field_guide_datapack_held_from_prod_compose(self):
        """HELD FROM PROD (field-test on beta first): no ACTIVE datapack list entry or
        mount for the field guide on prod. Commented-out HOLD markers are allowed.
        Un-hold = restore the prod compose DATAPACKS line + mount."""
        active = self._active_lines(PROD_COMPOSE)
        self.assertNotIn("newhaven_field_guide", active,
                         "field guide is held from prod: no active newhaven_field_guide datapack/mount")

    def test_field_guide_datapack_in_beta_compose_datapacks(self):
        active = self._active_lines(BETA_COMPOSE)
        self.assertIn("newhaven_field_guide", active,
                      "beta compose must actively mount and list newhaven_field_guide datapack")

    def test_patchouli_not_excluded_from_client_pack_generator(self):
        """gen-client-pack.sh must NOT list patchouli in EXCLUDE_SERVER_ONLY.
        client/modpack/ is generated; patchouli enters it automatically from compose's
        MODRINTH_PROJECTS because the generator mirrors the full server set."""
        gen_text = GEN_CLIENT_PACK.read_text()
        # EXCLUDE_SERVER_ONLY is a space-separated list on one or a few lines
        exclude_m = re.search(r'EXCLUDE_SERVER_ONLY="([^"]*)"', gen_text)
        if exclude_m:
            excluded = exclude_m.group(1).split()
            self.assertNotIn("patchouli", excluded,
                             "patchouli must not be server-only; clients need it to render the book")

    def test_ftb_field_guide_chapter_removed(self):
        """field_guide.snbt must no longer exist — content moved to Patchouli book."""
        stale = REPO_ROOT / "pack/config/ftbquests/quests/chapters/field_guide.snbt"
        self.assertFalse(stale.exists(),
                         "field_guide.snbt must be removed; guide content is now in the Patchouli book")

    def test_book_delivered_via_both_sided_core_jar(self):
        """The book def rides the newhaven-core jar to clients — that jar MUST be both-sided.

        Patchouli does not sync book definitions/content from server to client (issue #774 is
        an unanswered feature request). The client's BookRegistry only sees books packaged in
        mod jars it loads. newhaven-core is client=true in manifest.toml, so gen-client-pack.sh
        ships its jar (with the bundled book) to every client. If that flag ever flips to false,
        clients lose the book and get "Invalid book" again.
        """
        manifest = tomllib.loads((REPO_ROOT / "mods/manifest.toml").read_text())
        core = manifest["mods"]["newhaven-core"]
        self.assertTrue(core.get("client", False),
                        "newhaven-core must be client=true so the field guide book reaches clients")

    def test_core_declares_patchouli_dependency(self):
        """newhaven-core must declare patchouli so load order/registries are ready for the book."""
        toml_text = (CORE_RESOURCES / "META-INF/neoforge.mods.toml").read_text()
        self.assertIn('modId = "patchouli"', toml_text,
                      "newhaven-core neoforge.mods.toml must declare a patchouli dependency")
