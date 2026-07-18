package com.newhaven.tempo;

import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Per-entity attachments. One: the mother's {@link Expecting} gestation state, serialized so a
 * pending pregnancy survives save/reload.
 */
public final class TempoAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TempoMod.MOD_ID);

    public static final Supplier<AttachmentType<Expecting>> EXPECTING =
            ATTACHMENTS.register("expecting", () -> AttachmentType
                    .builder(() -> Expecting.NONE)
                    .serialize(Expecting.CODEC)
                    .build());

    private TempoAttachments() {}
}
