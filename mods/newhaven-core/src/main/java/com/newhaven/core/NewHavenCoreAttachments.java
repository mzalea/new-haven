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
 *   <li>{@link #ENTITY_LAST_SEEN} — on an {@code AgeableMob}: the {@code dayTime} it was last seen
 *       ticking, refreshed periodically while loaded. On reload the gap ages it up.</li>
 *   <li>{@link #CHUNK_REPOP_VERSION} — on a {@code LevelChunk}: the wildlife-repopulation ruleset
 *       version last applied. When the config version is higher, the chunk re-seeds on next load.</li>
 *   <li>{@link #CHUNK_REPOP_SEEN} — on a {@code LevelChunk}: the {@code dayTime} the chunk was last
 *       seen by repopulation, re-stamped on load + unload. Its own clock (not {@link #CHUNK_LAST_DAY})
 *       so the abandoned-gap read can't race Catchup's re-stamp; a large gap = long abandonment.</li>
 * </ul>
 *
 * Both default to {@link #UNSTAMPED}, which means "never seen" → no catch-up (avoids a brand-new
 * chunk or a freshly-spawned baby jumping forward from time zero).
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

    /** Last in-game day (dayTime/24000) a player claimed their Well Rested buff. -1 = never. */
    public static final Supplier<AttachmentType<Integer>> PLAYER_LAST_RESTED =
            ATTACHMENTS.register("player_last_rested", () -> AttachmentType
                    .builder(() -> -1)
                    .serialize(Codec.INT)
                    .copyOnDeath()
                    .build());

    private NewHavenCoreAttachments() {}
}
