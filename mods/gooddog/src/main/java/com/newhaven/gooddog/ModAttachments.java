package com.newhaven.gooddog;

import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, GoodDogMod.MOD_ID);

    /** Registration + home spot for a Good Dog; survives save/load. */
    public static final Supplier<AttachmentType<DogState>> DOG_STATE =
            ATTACHMENTS.register("state", () -> AttachmentType
                    .builder(() -> DogState.DEFAULT)
                    .serialize(DogState.CODEC)
                    .build());

    private ModAttachments() {}
}
