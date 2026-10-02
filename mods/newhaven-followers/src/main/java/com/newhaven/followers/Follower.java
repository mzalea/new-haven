package com.newhaven.followers;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

/**
 * One view over every kind of follower. Vanilla keeps ownership on two unrelated
 * classes ({@code TamableAnimal} for wolves, cats, parrots and Naturalist's
 * hedgehog; {@code AbstractHorse} for horses), so the rest of the mod talks to
 * this instead. Get one with {@link Followers#of(net.minecraft.world.entity.Entity)}.
 */
public interface Follower {

    /** How a follower walks with its owner: path speed, the distance it starts following at, and where it stops. */
    record FollowTuning(double speed, float start, float stop) {}

    Mob mob();

    Optional<UUID> ownerUuid();

    boolean isOwnedBy(Player player);

    boolean isTamed();

    /** Tame and give to this owner in one step. */
    void setOwner(UUID owner);

    /** Back to the wild: no owner, no tame flag, standing. */
    void untame();

    /** Can hold a sitting pose (horses cannot). */
    boolean canSit();

    void setSitting(boolean sitting);

    /** Can't path right now: leashed, ridden, riding, sitting. */
    boolean unableToMove();

    FollowTuning tuning();

    default Optional<FollowerLink> link() {
        return mob().getData(FollowerAttachments.LINK);
    }

    default void link(Optional<FollowerLink> link) {
        mob().setData(FollowerAttachments.LINK, link);
    }
}
