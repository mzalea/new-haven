package com.newhaven.villagers;

import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

/**
 * Stops villagers from summoning iron golems, which is what turns a villager pen into an
 * infinite iron farm.
 *
 * <p>Vanilla {@code Villager#spawnGolemIfNeeded} is the only thing that spawns an iron golem as
 * {@link MobSpawnType#MOB_SUMMONED}; it goes through {@code SpawnUtil.trySpawnMob}, which fires
 * {@link FinalizeSpawnEvent} and discards the mob when the spawn is cancelled. Golems a player
 * builds from iron blocks and a pumpkin never fire this event, and golems placed with a village
 * at worldgen use a different spawn type, so both are untouched.
 */
@EventBusSubscriber(modid = NewhavenVillagersMod.MOD_ID)
public final class VillagerGolemBlock {
    private VillagerGolemBlock() {}

    @SubscribeEvent
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (event.getSpawnType() == MobSpawnType.MOB_SUMMONED && event.getEntity() instanceof IronGolem) {
            event.setSpawnCancelled(true);
        }
    }
}
