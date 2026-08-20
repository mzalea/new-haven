package com.newhaven.gooddog;

import com.mojang.serialization.Codec;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.UUIDUtil;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, GoodDogMod.MOD_ID);

    /** Serializes an {@code Optional<UUID>} for the wolf's back-pointer. */
    private static final Codec<Optional<UUID>> OPTIONAL_UUID =
            UUIDUtil.CODEC.optionalFieldOf("id").codec();

    /**
     * The owner's authoritative pack roster, on the {@code Player}. {@code
     * copyOnDeath} carries it through respawn; serialization carries it through
     * logout and restart (newhaven-core {@code PLAYER_LAST_RESTED} idiom).
     */
    public static final Supplier<AttachmentType<DogRoster>> DOG_ROSTER =
            ATTACHMENTS.register("roster", () -> AttachmentType
                    .builder(() -> DogRoster.EMPTY)
                    .serialize(DogRoster.CODEC)
                    .copyOnDeath()
                    .build());

    /**
     * A live Good Dog's stable {@code dogId}, on the Wolf — the entity → slot
     * back-pointer (hearthfolk's residentId-on-the-villager). Empty = a plain
     * wolf. Serialized so it survives save/load; not copied (wolves don't respawn).
     */
    public static final Supplier<AttachmentType<Optional<UUID>>> DOG_ID =
            ATTACHMENTS.register("dog_id", () -> AttachmentType
                    .<Optional<UUID>>builder(Optional::empty)
                    .serialize(OPTIONAL_UUID)
                    .build());

    private ModAttachments() {}
}
