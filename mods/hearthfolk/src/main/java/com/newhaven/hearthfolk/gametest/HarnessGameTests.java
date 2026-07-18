package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * GameTests run only under the headless {@code runGameTestServer} gate (spec
 * §9.2), never in a shipped server — they're keyed off the
 * {@code neoforge.enabledGameTestNamespaces} property set in build.gradle.
 *
 * <p>Every test uses the shared flat {@code hearthfolk:arena} structure
 * (data/hearthfolk/structure/arena.nbt) and builds its own content at runtime,
 * so there's one template to maintain instead of one per scenario.
 *
 * <p>This holder proves the integration layer works end to end: the mod loads,
 * the arena spins up, an entity spawns, and world state is assertable. Feature
 * GameTests (stand claim, deposit, non-owner extraction, ledger wake
 * reconciliation) live in their own holders next to the systems they cover.
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class HarnessGameTests {

    /** The arena builds, a villager spawns and is alive: the harness works. */
    @GameTest(template = "arena")
    public void harnessSpawnsVillager(GameTestHelper helper) {
        Villager villager = helper.spawn(EntityType.VILLAGER, 4, 1, 4);
        helper.assertEntityPresent(EntityType.VILLAGER);
        if (!villager.isAlive()) {
            helper.fail("spawned villager was not alive");
        }
        helper.succeed();
    }
}
