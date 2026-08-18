package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

/**
 * Restricts natural thrasher spawns (Upgrade Aquatic thrasher + great_thrasher) to night OR an active
 * thunderstorm, so open water is only dangerous when it should feel dangerous. Upgrade Aquatic's own
 * spawn rule is night-only via its "Thrasher daytime spawn chance"; that chance is raised to 1.0 in
 * config-overrides/upgrade_aquatic-common.toml so every daytime attempt reaches this gate, and we cancel
 * the ones that land in clear daylight. Net rule: spawn at night always, in daytime only while thundering.
 *
 * <p>Matched by entity-type id, so newhaven-core keeps no compile/runtime dependency on Upgrade Aquatic —
 * a no-op when the mod is absent. Only NATURAL / CHUNK_GENERATION spawns are gated; spawn eggs, {@code
 * /summon}, and spawners are left alone. Server-side only.
 *
 * <p>NOTE the coupling: this gate is what makes the raised daytime chance safe. If it is turned off while
 * the Upgrade Aquatic daytime chance is still 1.0, thrashers spawn around the clock.
 */
public final class ThrasherSpawnEvents {

    private static final ResourceLocation THRASHER =
            ResourceLocation.fromNamespaceAndPath("upgrade_aquatic", "thrasher");
    private static final ResourceLocation GREAT_THRASHER =
            ResourceLocation.fromNamespaceAndPath("upgrade_aquatic", "great_thrasher");

    private ThrasherSpawnEvents() {}

    @SubscribeEvent
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (!NewHavenCoreConfig.THRASHER_WEATHER_GATE_ENABLED.get()) {
            return;
        }
        MobSpawnType type = event.getSpawnType();
        if (type != MobSpawnType.NATURAL && type != MobSpawnType.CHUNK_GENERATION) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (!THRASHER.equals(id) && !GREAT_THRASHER.equals(id)) {
            return;
        }
        ServerLevel level = event.getLevel().getLevel();
        if (!level.isNight() && !level.isThundering()) {
            event.setSpawnCancelled(true);
        }
    }
}
