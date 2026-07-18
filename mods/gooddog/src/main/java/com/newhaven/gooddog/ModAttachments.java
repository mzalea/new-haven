package com.newhaven.gooddog;

import com.newhaven.gooddog.trail.CourierState;
import java.util.function.Supplier;
import net.minecraft.world.item.component.ItemContainerContents;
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

    /** Courier binding + in-flight travel (§5 C2); survives restart mid-run. */
    public static final Supplier<AttachmentType<CourierState>> COURIER =
            ATTACHMENTS.register("courier", () -> AttachmentType
                    .builder(() -> CourierState.DEFAULT)
                    .serialize(CourierState.CODEC)
                    .build());

    /** The 5-slot courier saddlebag (§5 C2); spills on death via KeepsakeEvents. */
    public static final Supplier<AttachmentType<ItemContainerContents>> SADDLEBAG =
            ATTACHMENTS.register("saddlebag", () -> AttachmentType
                    .builder(() -> ItemContainerContents.EMPTY)
                    .serialize(ItemContainerContents.CODEC)
                    .build());

    private ModAttachments() {}
}
