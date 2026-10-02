package com.newhaven.followers;

import com.mojang.serialization.Codec;
import java.util.Optional;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class FollowerAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, NewHavenFollowersMod.MOD_ID);

    private static final Codec<Optional<FollowerLink>> OPTIONAL_LINK =
            FollowerLink.CODEC.optionalFieldOf("link").codec();

    /**
     * The owner's authoritative roster, on the {@code Player}. {@code copyOnDeath}
     * carries it through respawn; serialization carries it through logout and restart.
     */
    public static final Supplier<AttachmentType<FollowerRoster>> ROSTER =
            ATTACHMENTS.register("roster", () -> AttachmentType
                    .builder(() -> FollowerRoster.EMPTY)
                    .serialize(FollowerRoster.CODEC)
                    .copyOnDeath()
                    .build());

    /** A live follower's link to its slot, on the entity. Empty = a plain tamed animal. */
    public static final Supplier<AttachmentType<Optional<FollowerLink>>> LINK =
            ATTACHMENTS.register("link", () -> AttachmentType
                    .<Optional<FollowerLink>>builder(Optional::empty)
                    .serialize(OPTIONAL_LINK)
                    .build());

    private FollowerAttachments() {}
}
