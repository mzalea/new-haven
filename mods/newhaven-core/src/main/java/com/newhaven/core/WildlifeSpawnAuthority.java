package com.newhaven.core;

import com.newhaven.core.wildlife.WildlifeRuleset;
import com.newhaven.core.wildlife.WildlifeRulesetBridge;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

/**
 * The subtractive half of "the ruleset owns wildlife": for a NATURAL or CHUNK_GENERATION spawn in an
 * overworld biome the ruleset governs, if the mob's species is not listed for that biome+category, the
 * spawn is cancelled. So editing {@code wildlife/<biome>.json} to drop a species stops it from spawning
 * naturally too — not just from the reseed — and a species the ruleset never lists never appears.
 * (The reseed remains the additive half; enforcement caps density; this owns composition.)
 *
 * <p>Cheap and event-driven — one check per spawn attempt, no scan loop, mirroring {@link
 * ThrasherSpawnEvents}. Early-outs in cost order (master flag → spawn type → governed category → biome
 * in ruleset) keep it O(1) when idle. Ungoverned biomes/categories are left entirely to vanilla, so it
 * is safe to run with a partial ruleset. Only NATURAL/CHUNK_GENERATION are touched: spawners, spawn
 * eggs, breeding, {@code /summon}, reinforcements, and the mod's own reseed (which spawns via
 * CHUNK_GENERATION but only ever the ruleset's own picks, so it can never veto itself) are unaffected —
 * breeding is {@code MobSpawnType.BREEDING}, so a player's herd still reproduces freely.
 * Off by default (prod-safe); armed by {@code /repopcal authority on} or the config flag.
 */
public final class WildlifeSpawnAuthority {

    private WildlifeSpawnAuthority() {}

    @SubscribeEvent
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (!NewHavenCoreConfig.REPOP_SPAWN_AUTHORITY_ENABLED.get()) {
            return;
        }
        MobSpawnType type = event.getSpawnType();
        if (type != MobSpawnType.NATURAL && type != MobSpawnType.CHUNK_GENERATION) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }
        ServerLevel level = event.getLevel().getLevel();
        if (level.dimension() != Level.OVERWORLD) {
            return;
        }
        Holder<Biome> biome = level.getBiome(mob.blockPosition());
        String biomeId = WildlifeRulesetBridge.biomeId(biome);
        String category = mob.getType().getCategory().getName();
        if (biomeId == null || !WildlifeRuleset.governs(biomeId, category)) {
            return; // the ruleset makes no claim here — vanilla decides
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (!WildlifeRuleset.allows(biomeId, category, id.toString())) {
            event.setSpawnCancelled(true);
        }
    }
}
