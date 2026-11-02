from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location(
    "gen_modlists", ROOT / "scripts" / "gen-modlists.py"
)
assert SPEC and SPEC.loader
gm = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(gm)


def _row(name, side="Both", notes="", version="1.0", category="Test"):
    return {"name": name, "side": side, "notes": notes,
            "version": version, "category": category}


class NormTests(unittest.TestCase):
    def test_connector_and_loader_words_dropped(self) -> None:
        # the slug and the display name must collapse to the same key
        self.assertEqual(gm.norm("Friends & Foes"), gm.norm("friends-and-foes-forge"))

    def test_punctuation_and_case_ignored(self) -> None:
        self.assertEqual(gm.norm("YUNG's API"), gm.norm("yungs-api"))

    def test_distinct_mods_do_not_collapse(self) -> None:
        self.assertNotEqual(gm.norm("Create"), gm.norm("Create: Dragons Plus"))


class SlugNoteTests(unittest.TestCase):
    def test_explicit_slug_extracted(self) -> None:
        rows = [_row("Storage Labels", notes="Modrinth slug `labels` (x6r7yhfi)")]
        self.assertEqual(gm.slug_note_map(rows), {"labels": "Storage Labels"})

    def test_row_without_slug_note_absent(self) -> None:
        self.assertEqual(gm.slug_note_map([_row("Sodium")]), {})

    def test_slug_with_dots_extracted(self) -> None:
        rows = [_row("Create: Steam 'n' Rails", notes="Modrinth slug `create-steam-n-rails-1.21.1`")]
        self.assertEqual(gm.slug_note_map(rows),
                         {"create-steam-n-rails-1.21.1": "Create: Steam 'n' Rails"})


class ReconcileTests(unittest.TestCase):
    def test_explicit_slug_note_matches(self) -> None:
        rows = [_row("Storage Labels", notes="Modrinth slug `labels`")]
        out = gm.reconcile(rows, ["labels"], [], [], [])
        self.assertNotIn("- `labels`", out)

    def test_name_match_claims_slug(self) -> None:
        out = gm.reconcile([_row("Sodium")], ["sodium"], [], [], [])
        self.assertNotIn("- `sodium`", out)

    def test_unmatched_slug_is_reported(self) -> None:
        out = gm.reconcile([_row("Sodium")], ["some-unlisted-mod"], [], [], [])
        self.assertIn("- `some-unlisted-mod`", out)

    def test_ambiguous_containment_is_reported_not_guessed(self) -> None:
        # when a slug is contained in more than one row name the match is
        # ambiguous, so it must be reported rather than assigned arbitrarily
        rows = [_row("Let's Do: Vinery"), _row("Let's Do: Meadow")]
        out = gm.reconcile(rows, ["letsdo"], [], [], [])
        self.assertIn("- `letsdo`", out)

    def test_unique_containment_claims_the_only_candidate(self) -> None:
        # documents the real behaviour of the containment pass: an addon slug
        # that uniquely contains a base row name DOES claim that row, so an
        # addon needing its own row will not be reported while the base row
        # is unclaimed
        out = gm.reconcile([_row("Create")], ["create-connected"], [], [], [])
        self.assertNotIn("- `create-connected`", out)

    def test_datapack_delivered_row_not_flagged(self) -> None:
        # regression: a row shipped as a datapack has no MODRINTH slug, and must
        # not be reported as a row with no compose source
        rows = [_row("Revamped Shipwrecks")]
        out = gm.reconcile(rows, [], [], [], [], ["revamped_shipwrecks"])
        self.assertNotIn("- Revamped Shipwrecks", out)

    def test_row_with_no_source_at_all_is_flagged(self) -> None:
        out = gm.reconcile([_row("Phantom Mod")], [], [], [], [])
        self.assertIn("- Phantom Mod", out)

    def test_client_only_row_is_not_reconciled_against_compose(self) -> None:
        # compose describes the server; Client rows are out of scope either way
        out = gm.reconcile([_row("Iris", side="Client")], [], [], [], [])
        self.assertNotIn("- Iris", out)


class ParseShippingRowsTests(unittest.TestCase):
    def _parse(self, text: str):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "modlist.md"
            path.write_text(text, encoding="utf-8")
            original = gm.MODLIST
            gm.MODLIST = path
            try:
                return gm.parse_shipping_rows()
            finally:
                gm.MODLIST = original

    def test_shipping_row_parsed_with_category(self) -> None:
        rows = self._parse(
            "## Shipping\n\n### Cooking\n"
            "| Mod | Version | Side | Notes |\n"
            "|-----|---------|------|-------|\n"
            "| Farmer's Delight | 1.3.2 | Both | Core framework |\n"
        )
        self.assertEqual(len(rows), 1)
        self.assertEqual(rows[0]["name"], "Farmer's Delight")
        self.assertEqual(rows[0]["side"], "Both")
        self.assertEqual(rows[0]["version"], "1.3.2")
        self.assertEqual(rows[0]["category"], "Cooking")

    def test_gate_table_is_skipped_entirely(self) -> None:
        rows = self._parse(
            "## Shipping\n\n### Fishing\n"
            "| Mod | Gate | Side | Notes |\n"
            "|-----|------|------|-------|\n"
            "| Fishing Real | feel-test | Both | candidate |\n"
        )
        self.assertEqual(rows, [])

    def test_state_table_is_skipped_entirely(self) -> None:
        rows = self._parse(
            "## Shipping\n\n"
            "| Mod | State | Side | Notes |\n"
            "|-----|-------|------|-------|\n"
            "| Something | parked | Both | x |\n"
        )
        self.assertEqual(rows, [])

    def test_rows_outside_shipping_ignored(self) -> None:
        rows = self._parse(
            "## Deferred (post-launch)\n\n"
            "| Mod | Version | Side | Notes |\n"
            "|-----|---------|------|-------|\n"
            "| Scuba Gear | 1.0 | Both | later |\n"
        )
        self.assertEqual(rows, [])

    def test_non_install_side_value_rejected(self) -> None:
        rows = self._parse(
            "## Shipping\n\n"
            "| Mod | Version | Side | Notes |\n"
            "|-----|---------|------|-------|\n"
            "| Bogus | 1.0 | Maybe | not an install side |\n"
        )
        self.assertEqual(rows, [])

    def test_bold_and_backticks_stripped_from_name(self) -> None:
        rows = self._parse(
            "## Shipping\n\n"
            "| Mod | Version | Side | Notes |\n"
            "|-----|---------|------|-------|\n"
            "| `zz_newhaven_diet` | overlay | Server | datapack |\n"
        )
        self.assertEqual(rows[0]["name"], "zz_newhaven_diet")

    def test_table_without_version_column_still_parses(self) -> None:
        rows = self._parse(
            "## Shipping\n\n"
            "| Mod | Side | Notes |\n"
            "|-----|------|-------|\n"
            "| spark | Server | profiler |\n"
        )
        self.assertEqual(rows[0]["name"], "spark")
        self.assertEqual(rows[0]["version"], "")


class ParseComposeTests(unittest.TestCase):
    COMPOSE_TEXT = (
        "services:\n"
        "  mc:\n"
        "    environment:\n"
        "      MODRINTH_PROJECTS: |\n"
        "        sodium:AANobbMI\n"
        "        # a comment line inside the block\n"
        "        jei:u6dRKJwZ\n"
        "      OTHER_KEY: value\n"
        "    volumes:\n"
        '      - "../mods-vendored/backpacked-neoforge-1.21.1-3.0.5.jar:/data/mods/b.jar:ro"\n'
        '      - "../mods/gooddog/build/libs/gooddog-0.1.0.jar:/data/mods/gooddog.jar:ro"\n'
        '      #- "../mods/retired/build/libs/retired-0.1.0.jar:/data/mods/retired.jar:ro"\n'
        '      - "../pack/datapacks/revamped_shipwrecks:/datapacks-src/revamped_shipwrecks:ro"\n'
        '      - "../pack/worldgen/lithosphere 1.7 15.08.2025.zip:/datapacks-src/l.zip:ro"\n'
    )

    def _parse(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "compose.yml"
            path.write_text(self.COMPOSE_TEXT, encoding="utf-8")
            original = gm.COMPOSE
            gm.COMPOSE = path
            try:
                return gm.parse_compose()
            finally:
                gm.COMPOSE = original

    def test_slugs_parsed_and_comments_skipped(self) -> None:
        slugs = self._parse()[0]
        self.assertEqual(slugs, ["sodium", "jei"])

    def test_env_block_ends_at_next_key(self) -> None:
        self.assertNotIn("OTHER_KEY", self._parse()[0])

    def test_vendored_jar_collected(self) -> None:
        self.assertIn("backpacked-neoforge-1.21.1-3.0.5.jar", self._parse()[1])

    def test_commented_custom_mount_ignored(self) -> None:
        custom = self._parse()[2]
        self.assertIn("gooddog", custom)
        self.assertNotIn("retired", custom)

    def test_datapack_mounts_collected(self) -> None:
        self.assertIn("revamped_shipwrecks", self._parse()[4])


class CleanVersionTests(unittest.TestCase):
    def test_base_mc_release_prefix_before_mod_version(self) -> None:
        self.assertEqual(gm.clean_version("1.21.0-1.0.5", "1.21.1"), "1.0.5")

    def test_standalone_version_is_not_a_mc_prefix(self) -> None:
        self.assertEqual(gm.clean_version("1.21.0", "1.21.1"), "1.21.0")

    def test_strips_loader_and_mc_version_suffix(self) -> None:
        self.assertEqual(
            gm.clean_version("0.3.0-beta.2+neoforge-mc1.21.1", "1.21.1"), "0.3.0-beta.2")

    def test_plain_semver_filename(self) -> None:
        self.assertEqual(gm.clean_version("create-central-kitchen-2.6.0.jar", "1.21.1"), "2.6.0")

    def test_mc_version_appearing_before_mod_version(self) -> None:
        self.assertEqual(gm.clean_version("Aquaculture-1.21.1-2.7.21.jar", "1.21.1"), "2.7.21")

    def test_mod_version_appearing_before_bare_mc_short(self) -> None:
        # a bare "1.21" (no patch) leftover after the loader word is dropped
        # must not be picked over the real, more specific mod version
        self.assertEqual(
            gm.clean_version("trashcans-1.1.0-neoforge-mc1.21.jar", "1.21.1"), "1.1.0")

    def test_no_version_token_returns_none(self) -> None:
        self.assertIsNone(gm.clean_version("no-digits-here.jar", "1.21.1"))

    def test_single_digit_major_with_beta_suffix(self) -> None:
        # regression: a lone major version (no dotted segment) before a beta
        # suffix must still match, not just multi-segment versions
        self.assertEqual(
            gm.clean_version("v4-beta.11+1.21.1-neoforge", "1.21.1"), "4-beta.11")


class MatchSlugsToRowsTests(unittest.TestCase):
    def test_exact_norm_match(self) -> None:
        rows = [_row("Sodium")]
        self.assertEqual(gm.match_slugs_to_rows(["sodium"], rows), {"sodium": "Sodium"})

    def test_explicit_note_beats_fuzzy_matching(self) -> None:
        rows = [_row("Just Enough Items (JEI)", notes="Modrinth slug `jei`")]
        self.assertEqual(gm.match_slugs_to_rows(["jei"], rows), {"jei": "Just Enough Items (JEI)"})

    def test_unmatched_slug_is_dropped_not_guessed(self) -> None:
        rows = [_row("Sodium")]
        self.assertEqual(gm.match_slugs_to_rows(["some-unlisted-mod"], rows), {})


class DeriveVersionsTests(unittest.TestCase):
    def test_derived_version_overrides_stale_typed_value(self) -> None:
        rows = [_row("Create: Slice & Dice", notes="Modrinth slug `slice-and-dice`",
                      version="4.3.2")]
        original_pins = gm.pinned_version_ids
        original_fetch = gm.fetch_version_numbers
        gm.pinned_version_ids = lambda: {"slice-and-dice": "N67LJgrN"}
        gm.fetch_version_numbers = lambda ids: {"N67LJgrN": "4.3.3"}
        try:
            self.assertEqual(gm.derive_versions(rows), {"Create: Slice & Dice": "4.3.3"})
        finally:
            gm.pinned_version_ids = original_pins
            gm.fetch_version_numbers = original_fetch

    def test_row_with_no_pin_is_absent_from_result(self) -> None:
        rows = [_row("Custom Mod")]
        original_pins = gm.pinned_version_ids
        original_fetch = gm.fetch_version_numbers
        gm.pinned_version_ids = lambda: {}
        gm.fetch_version_numbers = lambda ids: {}
        try:
            self.assertEqual(gm.derive_versions(rows), {})
        finally:
            gm.pinned_version_ids = original_pins
            gm.fetch_version_numbers = original_fetch


class RewriteModlistVersionsTests(unittest.TestCase):
    def _rewrite(self, text: str, name_versions: dict):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "modlist.md"
            path.write_text(text, encoding="utf-8")
            original = gm.MODLIST
            gm.MODLIST = path
            try:
                return gm.rewrite_modlist_versions(name_versions)
            finally:
                gm.MODLIST = original

    def test_matching_row_gets_new_version(self) -> None:
        out = self._rewrite(
            "## Shipping\n\n### Cooking\n"
            "| Mod | Version | Side | Notes |\n"
            "|-----|---------|------|-------|\n"
            "| Farmer's Delight | 1.3.1 | Both | Core framework |\n",
            {"Farmer's Delight": "1.3.2"},
        )
        self.assertIn("| Farmer's Delight | 1.3.2 | Both | Core framework |", out)

    def test_row_with_no_derived_version_is_untouched(self) -> None:
        text = (
            "## Shipping\n\n### Custom\n"
            "| Mod | Version | Side | Notes |\n"
            "|-----|---------|------|-------|\n"
            "| GoodDog | 0.1.0 | Server | custom jar |\n"
        )
        self.assertEqual(self._rewrite(text, {}), text)

    def test_non_shipping_table_is_untouched(self) -> None:
        text = (
            "## Deferred (post-launch)\n\n"
            "| Mod | Version | Side | Notes |\n"
            "|-----|---------|------|-------|\n"
            "| Scuba Gear | 1.0 | Both | later |\n"
        )
        self.assertEqual(self._rewrite(text, {"Scuba Gear": "9.9.9"}), text)


class RepoStateTests(unittest.TestCase):
    def test_repo_modlist_is_fully_reconciled(self) -> None:
        # both directions of the compose reconciliation must be clean; a new mod
        # added to compose without a modlist row should fail here, not silently
        slugs, other, custom, zips, datapacks = gm.parse_compose()
        out = gm.reconcile(gm.parse_shipping_rows(), slugs, other, custom,
                           zips, datapacks)
        body = out.split("### Compose slugs with no modlist row", 1)[1]
        unmatched_slugs, unmatched_rows = body.split(
            "### Shipping Both/Server rows with no compose slug", 1)
        self.assertIn("- none", unmatched_slugs,
                      f"compose slugs missing a modlist row:\n{unmatched_slugs}")
        self.assertIn("- none", unmatched_rows,
                      f"modlist rows with no compose source:\n{unmatched_rows}")


class OfflineMetadataTests(unittest.TestCase):
    def test_complete_snapshot_resolves_without_network(self):
        import json
        from unittest.mock import patch
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)/'metadata.json'
            path.write_text(json.dumps({'schema':1,'versions':{'abcdefgh':'1.2.3'}}))
            with patch.dict('os.environ', {'NH_MODRINTH_VERSIONS_CACHE':str(path)}), \
                 patch.object(gm.urllib.request, 'urlopen') as fetch:
                self.assertEqual(gm.fetch_version_numbers(['abcdefgh']), {'abcdefgh':'1.2.3'})
                fetch.assert_not_called()

    def test_missing_incomplete_or_malformed_snapshot_fails_without_network(self):
        import json
        from unittest.mock import patch
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)/'metadata.json'
            for content in ('{}','not json',json.dumps({'schema':1,'versions':{}}),
                            json.dumps({'schema':1,'versions':{'abcdefgh':None}})):
                path.write_text(content)
                with self.subTest(content=content), \
                     patch.dict('os.environ', {'NH_MODRINTH_VERSIONS_CACHE':str(path)}), \
                     patch.object(gm.urllib.request, 'urlopen') as fetch:
                    with self.assertRaises(RuntimeError):
                        gm.fetch_version_numbers(['abcdefgh'])
                    fetch.assert_not_called()


if __name__ == "__main__":
    unittest.main()
