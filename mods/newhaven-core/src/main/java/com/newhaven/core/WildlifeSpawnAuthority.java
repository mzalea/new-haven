package com.newhaven.core;

import com.newhaven.core.wildlife.CrowdCap;
import com.newhaven.core.wildlife.WildlifeRuleset;
import com.newhaven.core.wildlife.WildlifeRulesetBridge;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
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

    /**
     * Overworld monsters that reach the world through a special, non-biome-table spawner yet still
     * arrive as {@link MobSpawnType#NATURAL}. No biome's mob-spawn list names them, so the composition
     * allow-list would always cancel them — they must be exempt or they silently stop spawning whenever
     * authority is armed. Phantoms come from the insomnia {@code PhantomSpawner}, never a biome table.
     */
    private static final Set<String> COMPOSITION_EXEMPT = Set.of("minecraft:phantom");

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
        if (vetoesComposition(biomeId, category, id.toString())) {
            event.setSpawnCancelled(true);
            return;
        }
        // Local hostile crowd cap (grinder defuser): the species is permitted here, but if this footprint
        // is already saturated with hostiles, stop feeding it. The AABB count runs ONLY as the last gate
        // for a governed natural MONSTER spawn — never per-tick, never for animals — so idle cost is zero.
        if (mob.getType().getCategory() == MobCategory.MONSTER) {
            CrowdCap cap = effectiveCrowdCap(biomeId);
            if (cap != null && crowdedHostiles(level, mob, cap.radius()) >= cap.max()) {
                event.setSpawnCancelled(true);
            }
        }
    }

    /**
     * Whether composition authority must cancel a governed NATURAL/CHUNK_GENERATION spawn of
     * {@code entityId} — the caller has already established that {@code biomeId} governs {@code
     * category}. A species the biome's list does not name is vetoed, EXCEPT the special-spawner
     * exemptions ({@link #COMPOSITION_EXEMPT}), which never belong to a biome table. Pure and
     * Minecraft-free so the decision is unit-tested directly.
     */
    static boolean vetoesComposition(String biomeId, String category, String entityId) {
        return !COMPOSITION_EXEMPT.contains(entityId)
                && !WildlifeRuleset.allows(biomeId, category, entityId);
    }

    /**
     * The crowd cap in force for {@code biomeId}: the biome's own {@code crowd_cap} if it sets one, else
     * the global config default when {@code crowd_cap_enabled}, else {@code null} (no crowd governance).
     * Shared with {@link WildlifeRepopulation}'s despawn-side thinning so both seams use one resolution.
     */
    static CrowdCap effectiveCrowdCap(String biomeId) {
        CrowdCap cap = WildlifeRuleset.crowdCap(biomeId);
        if (cap != null) {
            return cap;
        }
        if (NewHavenCoreConfig.REPOP_CROWD_CAP_ENABLED.get()) {
            return new CrowdCap(NewHavenCoreConfig.REPOP_CROWD_CAP_RADIUS.get(),
                    NewHavenCoreConfig.REPOP_CROWD_CAP_MAX.get());
        }
        return null;
    }

    /** Hostiles (MONSTER category) already loaded within {@code radius} blocks of {@code mob}. */
    private static int crowdedHostiles(ServerLevel level, Mob mob, int radius) {
        AABB box = mob.getBoundingBox().inflate(radius);
        return level.getEntitiesOfClass(Mob.class, box,
                m -> m.getType().getCategory() == MobCategory.MONSTER).size();
    }
}
