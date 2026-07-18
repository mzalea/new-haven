package com.newhaven.gooddog;

import com.newhaven.gooddog.skills.SkillGoalManager;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative death → keepsake → revival flow (§3.3). One code path
 * shared by the {@code /gooddog revive} command, the collar item's use, and the
 * death handler, so "keep what's banked, lose what's in flight" is enforced in
 * exactly one place.
 */
public final class Revival {

    /**
     * Build the keepsake collar a downed dog leaves behind: its identity reduced
     * to the shaken baseline (§3.3) — level/points/skills kept, XP bar and
     * positive states zeroed. Composure is derived from level, so nothing extra
     * to store.
     */
    public static ItemStack keepsakeFor(Wolf dog) {
        DogTraining banked = dog.getData(ModAttachments.DOG_TRAINING).shakenBaseline();
        String name = dog.hasCustomName() ? dog.getCustomName().getString() : "";
        KeepsakeData data = new KeepsakeData(
                Optional.ofNullable(dog.getOwnerUUID()), name, banked);
        ItemStack collar = new ItemStack(ModItems.KEEPSAKE_COLLAR.get());
        collar.set(ModComponents.KEEPSAKE.get(), data);
        return collar;
    }

    /**
     * Revive the dog a keepsake collar carries: spawn a tamed wolf owned by the
     * original owner, restore its banked identity, and re-apply its skill goals.
     * Returns the revived dog, or empty if the stack isn't a keepsake collar.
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
        dog.setTame(true, true);
        data.owner().ifPresent(dog::setOwnerUUID);
        if (!data.name().isEmpty()) {
            dog.setCustomName(Component.literal(data.name()));
        }
        dog.setData(ModAttachments.DOG_TRAINING, data.training());
        level.addFreshEntity(dog);
        SkillGoalManager.sync(dog);
        return Optional.of(dog);
    }

    private Revival() {}
}
