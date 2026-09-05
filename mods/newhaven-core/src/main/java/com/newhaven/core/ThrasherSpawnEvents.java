package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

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

    /** ~10 s between daytime-cull sweeps — cheap, and thrashers only linger a few seconds past dawn. */
    private static final int CULL_INTERVAL = 200;

    private ThrasherSpawnEvents() {}

    /**
     * Daytime cull — the complement of the spawn gate. The gate stops <em>new</em> daytime thrashers,
     * but ones spawned overnight just keep swimming into the morning; without this, "no daytime thrashers"
     * only holds for freshly generated water. Every {@link #CULL_INTERVAL} ticks, in any level that is in
     * clear daytime, wild thrashers that aren't actively hunting a player are removed (they've moved off to
     * deeper water), so open water actually calms down by day. A thrasher mid-attack keeps its quarry until
     * it loses the target, then clears on a later sweep. Gated on the same {@code weather_gate} switch.
     */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!NewHavenCoreConfig.THRASHER_WEATHER_GATE_ENABLED.get()) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % CULL_INTERVAL != 0) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            if (level.isNight() || level.isThundering()) {
                continue; // only clear daytime water is meant to be calm
            }
            // Collect first, discard after: discard() mutates the level's entity section storage,
            // and doing that mid-iteration corrupts the getAllEntities() cursor (AIOOBE on the
            // backing array). Buffer the doomed thrashers, then remove them once the sweep is done.
            List<Mob> doomed = new ArrayList<>();
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof Mob mob && mob.getTarget() == null && isThrasher(mob)) {
                    doomed.add(mob);
                }
            }
            for (Mob mob : doomed) {
                mob.discard();
            }
        }
    }

    private static boolean isThrasher(Mob mob) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        return THRASHER.equals(id) || GREAT_THRASHER.equals(id);
    }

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
