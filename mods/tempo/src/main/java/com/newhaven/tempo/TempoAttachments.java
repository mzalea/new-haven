package com.newhaven.tempo;

import com.mojang.serialization.Codec;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Per-entity attachments, each serialized so its state survives save/reload:
 *
 * <ul>
 *   <li>{@link #EXPECTING} — the mother's {@link Expecting} gestation state.</li>
 *   <li>{@link #ANIMAL_LAST_MILKED} — the day/night-clock time a cow/mooshroom/goat was last milked
 *       ({@link MilkCooldown#NEVER} = never), read to enforce the milking cooldown. Travels with the
 *       animal so the cooldown can't be dodged by unloading its chunk.</li>
 * </ul>
 */
public final class TempoAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TempoMod.MOD_ID);

    public static final Supplier<AttachmentType<Expecting>> EXPECTING =
            ATTACHMENTS.register("expecting", () -> AttachmentType
                    .builder(() -> Expecting.NONE)
                    .serialize(Expecting.CODEC)
                    .build());

    public static final Supplier<AttachmentType<Long>> ANIMAL_LAST_MILKED =
            ATTACHMENTS.register("animal_last_milked", () -> AttachmentType
                    .builder(() -> MilkCooldown.NEVER)
                    .serialize(Codec.LONG)
                    .build());

    private TempoAttachments() {}
}
