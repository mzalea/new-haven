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

    /** Serializes an {@code Optional<UUID>} for entity back-pointers. */
    private static final Codec<Optional<UUID>> OPTIONAL_UUID =
            UUIDUtil.CODEC.optionalFieldOf("id").codec();

    /**
     * The owner's authoritative wolf roster, on the {@code Player}. {@code
     * copyOnDeath} carries it through respawn; serialization carries it through
     * logout and restart.
     */
    public static final Supplier<AttachmentType<DogRoster>> DOG_ROSTER =
            ATTACHMENTS.register("roster", () -> AttachmentType
                    .builder(() -> DogRoster.EMPTY)
                    .serialize(DogRoster.CODEC)
                    .copyOnDeath()
                    .build());

    /**
     * A live Good Dog's stable {@code dogId}, on the Wolf. Empty = a plain wolf.
     * Serialized so it survives save/load.
     */
    public static final Supplier<AttachmentType<Optional<UUID>>> DOG_ID =
            ATTACHMENTS.register("dog_id", () -> AttachmentType
                    .<Optional<UUID>>builder(Optional::empty)
                    .serialize(OPTIONAL_UUID)
                    .build());

    /**
     * Non-wolf companion roster (naturalist:bird, vanilla cat) on the {@code Player}.
     * Cap is shared with DOG_ROSTER — see {@link PetCapRules}.
     */
    public static final Supplier<AttachmentType<PetRoster>> PET_ROSTER =
            ATTACHMENTS.register("pet_roster", () -> AttachmentType
                    .builder(() -> PetRoster.EMPTY)
                    .serialize(PetRoster.CODEC)
                    .copyOnDeath()
                    .build());

    /**
     * A registered non-wolf companion's stable {@code petId}, on the entity.
     * Empty = not a tracked companion. Serialized so it survives save/load.
     */
    public static final Supplier<AttachmentType<Optional<UUID>>> PET_ID =
            ATTACHMENTS.register("pet_id", () -> AttachmentType
                    .<Optional<UUID>>builder(Optional::empty)
                    .serialize(OPTIONAL_UUID)
                    .build());

    private ModAttachments() {}
}
