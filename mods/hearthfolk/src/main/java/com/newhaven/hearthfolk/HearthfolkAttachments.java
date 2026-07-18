package com.newhaven.hearthfolk;

import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Per-entity attachments. v1 has one: the villager's role-install + claim state
 * ({@link VillagerRoleState}). Village-scoped state (registry, ledger, treasury)
 * lives in SavedData, not here.
 */
public final class HearthfolkAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, HearthfolkMod.MOD_ID);

    public static final Supplier<AttachmentType<VillagerRoleState>> ROLE_STATE =
            ATTACHMENTS.register("role_state", () -> AttachmentType
                    .builder(() -> VillagerRoleState.DEFAULT)
                    .serialize(VillagerRoleState.CODEC)
                    .build());

    private HearthfolkAttachments() {}
}
