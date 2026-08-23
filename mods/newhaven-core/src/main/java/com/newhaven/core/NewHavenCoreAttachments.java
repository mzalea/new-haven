package com.newhaven.core;

import com.mojang.serialization.Codec;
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
 *       version last applied. When the config version is higher, the chunk re-seeds on next load.</li>
 *   <li>{@link #CHUNK_REPOP_SEEN} — RESERVED for the deferred re-wild pass: on a {@code LevelChunk} it
 *       would carry the {@code dayTime} the chunk was last seen (its own clock, not
 *       {@link #CHUNK_LAST_DAY}, so an abandoned-gap read can't race Catchup's re-stamp; a large gap =
 *       long abandonment). Registered but currently unwritten — first-visit repop does not use it.</li>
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
     * On a {@code LevelChunk}: the tree-artifact-cleanup ruleset version last applied. A chunk is swept
     * once when its stored version is behind the config, then stamps it — bump the config version to
     * re-sweep the world.
     */
    public static final Supplier<AttachmentType<Integer>> CHUNK_TREE_CLEANUP_VERSION =
            ATTACHMENTS.register("chunk_tree_cleanup_version", () -> AttachmentType
                    .builder(() -> 0)
                    .serialize(Codec.INT)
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

    private NewHavenCoreAttachments() {}
}
