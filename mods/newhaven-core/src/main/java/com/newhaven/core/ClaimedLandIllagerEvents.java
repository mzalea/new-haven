package com.newhaven.core;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

/**
 * Homestead peace: illagers (pillager, vindicator, evoker, illusioner) do not <em>world-spawn</em>
 * inside OPAC-claimed land. This is what lets a player take over a pillager outpost. The Towns &amp;
 * Towers {@code pillager_outpost_*} structures carry vanilla-style {@code spawn_overrides} that keep
 * respawning pillagers around the tower indefinitely, so an outpost is a siege that never ends. Once a
 * player claims those chunks with Open Parties and Claims the structure spawner falls silent and the
 * outpost becomes a home. Unclaimed outposts are untouched and stay a real encounter — the gate is
 * scoped to claimed land, so it is per-player, not a server-wide declaw.
 *
 * <p>Only world-spawn paths are gated ({@link MobSpawnType#NATURAL} — the outpost/patrol spawner route
 * — plus {@link MobSpawnType#CHUNK_GENERATION}, {@link MobSpawnType#STRUCTURE} and
 * {@link MobSpawnType#PATROL}). Deliberate placement is always honored: spawn eggs, {@code /summon},
 * spawners, dispensers, and raids ({@link MobSpawnType#EVENT}) still work on claimed land, so an admin
 * can place an illager and a raid a player brought on themselves still lands.
 *
 * <p>Claims are per-dimension, so this is dimension-agnostic; server-side. No-op when OPAC is absent —
 * {@link OpacBridge} then reports every chunk unclaimed, so nothing is ever cancelled (verified by the
 * GameTest, which runs without OPAC on the classpath). Config-gated.
 */
public final class ClaimedLandIllagerEvents {

    private ClaimedLandIllagerEvents() {}

    /**
     * True if this spawn is a candidate for the claimed-land gate: an illager arriving by a world-spawn
     * path. Deliberate placement (spawn egg, command, spawner, dispenser, raid, etc.) returns false.
     * The event cancels only when this is true <em>and</em> the chunk is OPAC-claimed. Pure so the
     * type/spawn-path rule is unit-testable without a live claim.
     */
    public static boolean isGatedWorldSpawn(Entity entity, MobSpawnType type) {
        if (!(entity instanceof AbstractIllager)) {
            return false;
        }
        return switch (type) {
            case NATURAL, CHUNK_GENERATION, STRUCTURE, PATROL -> true;
            default -> false;
        };
    }

    @SubscribeEvent
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (!NewHavenCoreConfig.HOMESTEAD_ILLAGER_GATE_ENABLED.get()) {
            return;
        }
        if (!isGatedWorldSpawn(event.getEntity(), event.getSpawnType())) {
            return;
        }
        ServerLevel level = event.getLevel().getLevel();
        ChunkPos cpos = new ChunkPos(event.getEntity().blockPosition());
        if (OpacBridge.isChunkClaimed(level, cpos)) {
            event.setSpawnCancelled(true);
        }
    }
}
