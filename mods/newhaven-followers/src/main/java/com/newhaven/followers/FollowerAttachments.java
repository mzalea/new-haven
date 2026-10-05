package com.newhaven.followers;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class FollowerAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, NewHavenFollowersMod.MOD_ID);

    // On the player: entity UUIDs walking with them.
    public static final Supplier<AttachmentType<List<UUID>>> PARTY =
            ATTACHMENTS.register("party", () -> AttachmentType
                    .<List<UUID>>builder(() -> List.of())
                    .serialize(UUIDUtil.CODEC.listOf())
                    .copyOnDeath()
                    .build());

    // On the animal: where it keeps to while not walking.
    public static final Supplier<AttachmentType<Optional<GlobalPos>>> ANCHOR =
            ATTACHMENTS.register("anchor", () -> AttachmentType
                    .<Optional<GlobalPos>>builder(Optional::empty)
                    .serialize(GlobalPos.CODEC.optionalFieldOf("anchor").codec())
                    .build());

    private FollowerAttachments() {}
}
