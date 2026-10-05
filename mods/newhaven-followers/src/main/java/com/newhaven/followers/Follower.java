package com.newhaven.followers;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;

public final class Follower {

    public record FollowTuning(double speed, float start, float stop) {}

    private static final FollowTuning WOLF = new FollowTuning(1.0, 10.0F, 2.0F);
    private static final FollowTuning CAT = new FollowTuning(1.0, 10.0F, 5.0F);
    private static final FollowTuning PARROT = new FollowTuning(1.0, 5.0F, 1.0F);
    private static final FollowTuning HORSE = new FollowTuning(1.0, 10.0F, 3.0F);

    private final Mob mob;
    private final TamableAnimal tamable;
    private final AbstractHorse horse;

    Follower(Mob mob) {
        this.mob = mob;
        this.tamable = mob instanceof TamableAnimal t ? t : null;
        this.horse = mob instanceof AbstractHorse h ? h : null;
    }

    public Mob mob() {
        return mob;
    }

    public Optional<UUID> ownerUuid() {
        return Optional.ofNullable(tamable != null ? tamable.getOwnerUUID() : horse.getOwnerUUID());
    }

    public boolean isOwnedBy(Player player) {
        return tamable != null ? tamable.isOwnedBy(player) : player.getUUID().equals(horse.getOwnerUUID());
    }

    public boolean isTamed() {
        return tamable != null ? tamable.isTame() : horse.isTamed();
    }

    public void setOwner(UUID owner) {
        if (tamable != null) {
            tamable.setTame(true, true);
            tamable.setOwnerUUID(owner);
        } else {
            horse.setTamed(true);
            horse.setOwnerUUID(owner);
        }
    }

    public void setSitting(boolean sitting) {
        if (tamable != null) {
            tamable.setOrderedToSit(sitting);
            tamable.setInSittingPose(sitting);
        }
    }

    public boolean unableToMove() {
        if (tamable != null) {
            return tamable.unableToMoveToOwner();
        }
        return horse.isLeashed() || horse.isVehicle() || horse.isPassenger();
    }

    public FollowTuning tuning() {
        EntityType<?> type = mob.getType();
        if (horse != null) {
            return HORSE;
        }
        if (type == EntityType.CAT) {
            return CAT;
        }
        if (type == EntityType.PARROT) {
            return PARROT;
        }
        return WOLF;
    }

    public Optional<GlobalPos> anchor() {
        return mob.getData(FollowerAttachments.ANCHOR);
    }

    public void anchor(Optional<GlobalPos> anchor) {
        mob.setData(FollowerAttachments.ANCHOR, anchor);
    }
}
