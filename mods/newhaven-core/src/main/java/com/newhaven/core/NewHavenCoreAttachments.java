package com.newhaven.core;

import com.mojang.serialization.Codec;
import java.util.Optional;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Serialized attachments that carry the catch-up clock across save/reload.
 *
 * <ul>
 *   <li>{@link #CHUNK_LAST_DAY} — on a {@code LevelChunk}: the {@code dayTime} up to which this
 *       chunk's crops have been simulated. Re-stamped to "now" on unload, so the gap on next load is
 *       exactly the unloaded span.</li>
 *   <li>{@link #ENTITY_LAST_SEEN} — legacy animal {@code dayTime} stamp. Retained so existing save
 *       data remains readable, but no longer used because Better Days changes its tick rate.</li>
 *   <li>{@link #ANIMAL_LAST_GAME_TIME} — on an {@code AgeableMob}: the server {@code gameTime} it
 *       last ticked. On reload the gap ages it at the same rate as a loaded animal.</li>
 *   <li>{@link #CHUNK_REPOP_VERSION} — on a {@code LevelChunk}: the wildlife-repopulation ruleset
 *       version last applied. When the config version is higher, the chunk gets an add-only attempt.</li>
 *   <li>{@link #CHUNK_REPOP_SEEN} — on a {@code LevelChunk}, the {@code dayTime} it unloaded or was
 *       last revisited by a real player (its own clock, not
 *       {@link #CHUNK_LAST_DAY}, so an abandoned-gap read can't race Catchup's re-stamp; a large gap =
 *       long abandonment). Recovery stamps every return before rolling to prevent reload rerolls.</li>
 * </ul>
 *
 * Catch-up clocks default to {@link #UNSTAMPED}, which means "never seen" → no catch-up (avoids a
 * brand-new chunk or a freshly-spawned baby jumping forward from time zero).
 */
public final class NewHavenCoreAttachments {

    public static final long UNSTAMPED = Long.MIN_VALUE;

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, NewHavenCoreMod.MOD_ID);

    public static final Supplier<AttachmentType<Long>> CHUNK_LAST_DAY =
            ATTACHMENTS.register("chunk_last_day", () -> AttachmentType
                    .builder(() -> UNSTAMPED)
                    .serialize(Codec.LONG)
                    .build());

    public static final Supplier<AttachmentType<Long>> ENTITY_LAST_SEEN =
            ATTACHMENTS.register("entity_last_seen", () -> AttachmentType
                    .builder(() -> UNSTAMPED)
                    .serialize(Codec.LONG)
                    .build());

    public static final Supplier<AttachmentType<Long>> ANIMAL_LAST_GAME_TIME =
            ATTACHMENTS.register("animal_last_game_time", () -> AttachmentType
                    .builder(() -> UNSTAMPED)
                    .serialize(Codec.LONG)
                    .build());

    public static final Supplier<AttachmentType<Integer>> CHUNK_REPOP_VERSION =
            ATTACHMENTS.register("chunk_repop_version", () -> AttachmentType
                    .builder(() -> 0)
                    .serialize(Codec.INT)
                    .build());

    public static final Supplier<AttachmentType<Long>> CHUNK_REPOP_SEEN =
            ATTACHMENTS.register("chunk_repop_seen", () -> AttachmentType
                    .builder(() -> UNSTAMPED)
                    .serialize(Codec.LONG)
                    .build());

    /**
     * On a {@code LevelChunk}: the wildlife auto-RESET version last applied. A chunk gets one reset
     * pass when its stored version is behind the config {@code reset_version}, then stamps it — bump the
     * config to arm a fresh map-wide re-evaluation. Default 0 pairs with the inert default reset_version.
     */
    public static final Supplier<AttachmentType<Integer>> CHUNK_RESET_VERSION =
            ATTACHMENTS.register("chunk_reset_version", () -> AttachmentType
                    .builder(() -> 0)
                    .serialize(Codec.INT)
                    .build());

    /**
     * On a {@code LevelChunk}: the tree-artifact-cleanup ruleset version last applied. A chunk is swept
     * once when its stored version is behind the config, then stamps it — bump the config version to
     * re-sweep the world.
     */
    public static final Supplier<AttachmentType<Integer>> CHUNK_TREE_CLEANUP_VERSION =
            ATTACHMENTS.register("chunk_tree_cleanup_version", () -> AttachmentType
                    .builder(() -> 0)
                    .serialize(Codec.INT)
                    .build());

    /**
     * On a {@code Mob}: an explicit "this animal belongs to a player, never purge it" claim. Serialized,
     * so it survives save/reload with the entity. Set by {@code /repopcal claim} and cleared by
     * {@code /repopcal unclaim}; read by {@link RepopCalibrationCommands#isWild} so every purge path
     * (clearwild, thinning) spares a claimed animal even when it is otherwise indistinguishable from a
     * wild one (a wild-caught, unnamed, untamed herd in a pen). Lets a wildlife-tuning purge wipe the
     * old population without touching claimed player stock. Default {@code false} = unclaimed.
     */
    public static final Supplier<AttachmentType<Boolean>> ANIMAL_CLAIMED =
            ATTACHMENTS.register("animal_claimed", () -> AttachmentType
                    .builder(() -> Boolean.FALSE)
                    .serialize(Codec.BOOL)
                    .build());

    /**
     * On a water {@code Mob}: placed by the wildlife water pass ({@link WildlifeRepopulation}). A marked
     * mob never natural-despawns (the {@code MobDespawnEvent} veto), which is what keeps seeded shoals
     * from evaporating the moment a player looks away — but it is NOT an ownership signal: the mob still
     * reads {@code isWild()}, so clearwild, thinning, and the version-bump reset may all remove it.
     * Deliberately not {@code PersistenceRequired}, which {@link RepopCalibrationCommands#isHardOwned}
     * treats as player-owned. Serialized so the no-despawn behavior survives reload.
     */
    public static final Supplier<AttachmentType<Boolean>> REPOP_SEEDED =
            ATTACHMENTS.register("repop_seeded", () -> AttachmentType
                    .builder(() -> Boolean.FALSE)
                    .serialize(Codec.BOOL)
                    .build());

    /**
     * On a {@code Wolf}: spawned by the night wolf-pack encounter ({@link NightWolfPackEvents}). Marked
     * wolves are culled at clear daytime unless a player has since claimed them (tamed/named/leashed —
     * anything {@code !isWild()}), so an encounter that wasn't engaged with melts away by morning.
     * Serialized so a wolf that survives a restart still fades at dawn.
     */
    public static final Supplier<AttachmentType<Boolean>> WOLF_ENCOUNTER =
            ATTACHMENTS.register("wolf_encounter", () -> AttachmentType
                    .builder(() -> Boolean.FALSE)
                    .serialize(Codec.BOOL)
                    .build());

    /** Last in-game day (dayTime/24000) a player claimed their Well Rested buff. -1 = never. */
    public static final Supplier<AttachmentType<Integer>> PLAYER_LAST_RESTED =
            ATTACHMENTS.register("player_last_rested", () -> AttachmentType
                    .builder(() -> -1)
                    .serialize(Codec.INT)
                    .copyOnDeath()
                    .build());

    /**
     * On a player: the overworld {@code dayTime} when they were last seen (logout, or their most recent
     * login). Read on the next login to report how much in-game time passed while away. {@link #UNSTAMPED}
     * = never seen, so a first-ever join shows no away line.
     */
    public static final Supplier<AttachmentType<Long>> PLAYER_LAST_SEEN_TICKS =
            ATTACHMENTS.register("player_last_seen_ticks", () -> AttachmentType
                    .builder(() -> UNSTAMPED)
                    .serialize(Codec.LONG)
                    .copyOnDeath()
                    .build());

    /**
     * The Overworld Elder Portal interior last entered by this player. Nether-side portal travel
     * returns to this exact portal; an absent or no-longer-valid anchor falls back to world spawn.
     */
    public static final Supplier<AttachmentType<Optional<Long>>> PLAYER_ELDER_PORTAL_ANCHOR =
            ATTACHMENTS.register("player_elder_portal_anchor", () -> AttachmentType
                    .builder(Optional::<Long>empty)
                    .serialize(Codec.LONG.optionalFieldOf("pos").codec())
                    .copyOnDeath()
                    .build());

    /** True while the player's current Nether trip began through a normal Overworld portal. */
    public static final Supplier<AttachmentType<Boolean>> PLAYER_NORMAL_NETHER_TRIP =
            ATTACHMENTS.register("player_normal_nether_trip", () -> AttachmentType
                    .builder(() -> Boolean.FALSE)
                    .serialize(Codec.BOOL)
                    .copyOnDeath()
                    .build());

    private NewHavenCoreAttachments() {}
}
