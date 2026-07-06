package com.newhaven.gooddog;

import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, GoodDogMod.MOD_ID);

    public static final Supplier<AttachmentType<DogTraining>> DOG_TRAINING =
            ATTACHMENTS.register("training", () -> AttachmentType
                    .builder(() -> DogTraining.DEFAULT)
                    .serialize(DogTraining.CODEC)
                    .build());

    private ModAttachments() {}
}
