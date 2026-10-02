package com.newhaven.followers;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;

/** Horses: owned through {@link AbstractHorse}'s own tame flag and owner, no sitting. */
final class HorseFollower implements Follower {

    private static final FollowTuning HORSE = new FollowTuning(1.0, 10.0F, 3.0F);

    private final AbstractHorse horse;

    HorseFollower(AbstractHorse horse) {
        this.horse = horse;
    }

    @Override
    public Mob mob() {
        return horse;
    }

    @Override
    public Optional<UUID> ownerUuid() {
        return Optional.ofNullable(horse.getOwnerUUID());
    }

    @Override
    public boolean isOwnedBy(Player player) {
        return player.getUUID().equals(horse.getOwnerUUID());
    }

    @Override
    public boolean isTamed() {
        return horse.isTamed();
    }

    @Override
    public void setOwner(UUID owner) {
        horse.setTamed(true);
        horse.setOwnerUUID(owner);
    }

    @Override
    public void untame() {
        horse.setTamed(false);
        horse.setOwnerUUID(null);
    }

    @Override
    public boolean canSit() {
        return false;
    }

    @Override
    public void setSitting(boolean sitting) {
        // A horse has no sitting pose; it simply stands where it is.
    }

    @Override
    public boolean unableToMove() {
        return horse.isLeashed() || horse.isVehicle() || horse.isPassenger();
    }

    @Override
    public FollowTuning tuning() {
        return HORSE;
    }
}
