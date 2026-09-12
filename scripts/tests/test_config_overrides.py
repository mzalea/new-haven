import tomllib
import unittest
from pathlib import Path


class NewHavenCoreConfigOverrideTest(unittest.TestCase):
    def test_override_is_complete_source_of_truth(self):
        root = Path(__file__).resolve().parents[2]
        path = root / "server/config-overrides/newhaven_core-common.toml"
        with path.open("rb") as config_file:
            config = tomllib.load(config_file)

        expected_keys = {
            "catchup": {"enabled", "animal_growth_multiplier", "max_random_ticks_per_crop"},
            "hibernation": {"enabled"},
            "rest": {"enabled", "well_rested_seconds"},
            "snow": {"restrict_to_snow_biomes"},
            "drops": {"require_killer"},
            "tree_log_migration": {"enabled"},
            "tree_cleanup": {"enabled", "ruleset_version", "support_radius"},
            "thrasher_boat_hunt": {"enabled", "detection_range", "charge_speed"},
            "thrasher_spawn": {"weather_gate"},
            "predator_aggro": {"enabled", "follow_range"},
            "fish_predator_peace": {"enabled"},
            "bird_scout": {"enabled", "detection_range", "scan_interval_ticks", "alert_cooldown_ticks", "deploy_duration_ticks"},
            "repopulation": {
                "enabled", "ruleset_version", "spawn_chance", "target_creatures_per_chunk",
                "archetype_solo_weight", "archetype_parent_weight", "archetype_family_weight",
                "farm_encounter_chance",
                "rewild_after_days",
                "water_enabled", "water_spawn_chance",
                "target_water_ambient_per_chunk", "target_water_creature_per_chunk",
                "reset_version",
                "spawn_authority_enabled", "enforce_density_enabled",
                "thin_passive_overpopulation",
                "cap_water_creature_per_chunk", "cap_water_ambient_per_chunk", "cap_ambient_per_chunk",
            },
            "wolf_encounter": {
                "enabled", "nightly_chance", "min_distance", "max_distance",
                "pack_min", "pack_max",
            },
            "chunky_autopause": {"enabled", "resume_delay_seconds"},
            "buff_suppression": {"enabled", "suppress_beachparty", "suppress_crittersandcompanions"},
            "zombie_reinforcement": {"enabled", "chance_multiplier"},
            "bonemeal": {"partial_growth_enabled", "crop_stages_per_use"},
            "sapling_drops": {"disable_sapling_drops"},
            "vinery_grapevine_stem": {
                "enabled", "single_block_placement", "grow_percent_per_random_tick",
                "yield_divisor", "leaf_spread_chance",
            },
            "calendar": {"enabled", "join_message", "daily_actionbar", "season_announce"},
            "quest_firsts": {"enabled", "show_in_quest_book"},
            "feedback": {"enabled", "max_length"},
            "travel_balance": {"enabled", "boat_speed_multiplier", "horse_speed_multiplier"},
        }

        self.assertEqual(set(config), set(expected_keys))
        for section, keys in expected_keys.items():
            self.assertEqual(set(config[section]), keys, section)
        self.assertEqual(config["repopulation"]["target_creatures_per_chunk"], 4)
        self.assertEqual(config["repopulation"]["rewild_after_days"], 6)


if __name__ == "__main__":
    unittest.main()
