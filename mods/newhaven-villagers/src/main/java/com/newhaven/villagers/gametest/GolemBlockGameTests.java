package com.newhaven.villagers.gametest;

import com.newhaven.villagers.NewhavenVillagersMod;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.SpawnUtil;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * Headless proof that {@link com.newhaven.villagers.VillagerGolemBlock} cancels the villager
 * golem summon and nothing else. The summon runs through the exact {@code SpawnUtil} call vanilla
 * {@code Villager#spawnGolemIfNeeded} makes; the player-built golem runs through the real carved
 * pumpkin placement.
 */
@GameTestHolder(NewhavenVillagersMod.MOD_ID)
public class GolemBlockGameTests {

    private static int golems(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(IronGolem.class,
                new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16), IronGolem::isAlive).size();
    }

    /** The villager summon path finds room but spawns nothing. */
    @GameTest(template = "arena")
    public void villagerSummonedGolemIsCancelled(GameTestHelper helper) {
        var result = SpawnUtil.trySpawnMob(EntityType.IRON_GOLEM, MobSpawnType.MOB_SUMMONED,
                helper.getLevel(), helper.absolutePos(new BlockPos(4, 1, 4)), 10, 2, 6,
                SpawnUtil.Strategy.LEGACY_IRON_GOLEM);
        helper.assertTrue(result.isEmpty(), "villager-summoned golem should be cancelled");
        helper.assertValueEqual(golems(helper), 0, "golems in the arena");
        helper.succeed();
    }

    /** Iron blocks topped with a carved pumpkin still build a golem. */
    @GameTest(template = "arena")
    public void playerBuiltGolemStillSpawns(GameTestHelper helper) {
        // The arena floor is y=1; the pattern needs air beside the legs, so build from y=2.
        helper.setBlock(new BlockPos(4, 2, 4), Blocks.IRON_BLOCK);
        helper.setBlock(new BlockPos(4, 3, 4), Blocks.IRON_BLOCK);
        helper.setBlock(new BlockPos(3, 3, 4), Blocks.IRON_BLOCK);
        helper.setBlock(new BlockPos(5, 3, 4), Blocks.IRON_BLOCK);
        helper.setBlock(new BlockPos(4, 4, 4), Blocks.CARVED_PUMPKIN);
        helper.runAfterDelay(2, () -> {
            helper.assertValueEqual(golems(helper), 1, "player-built golems");
            helper.succeed();
        });
    }
}
