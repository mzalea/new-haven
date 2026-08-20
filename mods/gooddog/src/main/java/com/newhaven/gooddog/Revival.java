package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative death → keepsake → revival flow. One code path shared by
 * the collar item's use and the {@code /gooddog revive} command, so the revive
 * rules live in exactly one place.
 */
public final class Revival {

    /** Build the keepsake collar a downed dog leaves behind: owner, name, home. */
    public static ItemStack keepsakeFor(Wolf dog) {
        DogState state = dog.getData(ModAttachments.DOG_STATE);
        String name = dog.hasCustomName() ? dog.getCustomName().getString() : "";
        KeepsakeData data = new KeepsakeData(
                Optional.ofNullable(dog.getOwnerUUID()), name, state.home());
        ItemStack collar = new ItemStack(ModItems.KEEPSAKE_COLLAR.get());
        collar.set(ModComponents.KEEPSAKE.get(), data);
        return collar;
    }

    /**
     * Revive the dog a keepsake collar carries: spawn a registered tamed wolf
     * owned by the original owner at {@code pos}, restore its name and home, and
     * bring it back frail — at {@code reviveHealth} HP — so the owner feeds it
     * back up with meat. Returns the revived dog, or empty if the stack isn't a
     * keepsake collar.
     */
    public static Optional<Wolf> revive(ServerLevel level, ItemStack collar, Vec3 pos) {
        KeepsakeData data = collar.get(ModComponents.KEEPSAKE.get());
        if (data == null) {
            return Optional.empty();
        }
        Wolf dog = EntityType.WOLF.create(level);
        if (dog == null) {
            return Optional.empty();
        }
        dog.moveTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
        // setTame(..., true) applies taming side effects — it heals the wolf to
        // full and sets the tamed max-health attribute — so the frail revive
        // health must be set AFTER it or it gets overwritten.
        dog.setTame(true, true);
        UUID owner = data.owner().orElse(null);
        if (owner != null) {
            dog.setOwnerUUID(owner);
        }
        if (!data.name().isEmpty()) {
            dog.setCustomName(Component.literal(data.name()));
        }
        dog.setData(ModAttachments.DOG_STATE, new DogState(true, data.home()));
        level.addFreshEntity(dog);
        dog.setHealth(ReviveRules.clampReviveHealth(
                GoodDogConfig.REVIVE_HEALTH.get(), dog.getMaxHealth()));
        return Optional.of(dog);
    }

    private Revival() {}
}
