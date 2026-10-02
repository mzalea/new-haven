package com.newhaven.followers;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;

/** Wolves, cats, parrots, Naturalist's hedgehog: anything built on {@link TamableAnimal}. */
final class TamableFollower implements Follower {

    private static final FollowTuning WOLF = new FollowTuning(1.0, 10.0F, 2.0F);
    private static final FollowTuning CAT = new FollowTuning(1.0, 10.0F, 5.0F);
    private static final FollowTuning PARROT = new FollowTuning(1.0, 5.0F, 1.0F);

    private final TamableAnimal animal;

    TamableFollower(TamableAnimal animal) {
        this.animal = animal;
    }

    @Override
    public Mob mob() {
        return animal;
    }

    @Override
    public Optional<UUID> ownerUuid() {
        return Optional.ofNullable(animal.getOwnerUUID());
    }

    @Override
    public boolean isOwnedBy(Player player) {
        return animal.isOwnedBy(player);
    }

    @Override
    public boolean isTamed() {
        return animal.isTame();
    }

    @Override
    public void setOwner(UUID owner) {
        animal.setTame(true, true);
        animal.setOwnerUUID(owner);
    }

    @Override
    public void untame() {
        animal.setOrderedToSit(false);
        animal.setInSittingPose(false);
        animal.setTame(false, true);
        animal.setOwnerUUID(null);
    }

    @Override
    public boolean canSit() {
        return true;
    }

    @Override
    public void setSitting(boolean sitting) {
        animal.setOrderedToSit(sitting);
        animal.setInSittingPose(sitting);
    }

    @Override
    public boolean unableToMove() {
        return animal.unableToMoveToOwner();
    }

    @Override
    public FollowTuning tuning() {
        EntityType<?> type = animal.getType();
        if (type == EntityType.CAT) {
            return CAT;
        }
        if (type == EntityType.PARROT) {
            return PARROT;
        }
        return WOLF;
    }
}
