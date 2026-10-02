package com.newhaven.followers;

import java.util.Optional;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;

/** Wraps an entity as a {@link Follower} if its type is a party member. */
public final class Followers {

    public static Optional<Follower> of(Entity entity) {
        if (entity == null || !entity.getType().is(FollowerTags.PARTY_MEMBERS)) {
            return Optional.empty();
        }
        if (entity instanceof TamableAnimal tamable) {
            return Optional.of(new TamableFollower(tamable));
        }
        if (entity instanceof AbstractHorse horse) {
            return Optional.of(new HorseFollower(horse));
        }
        return Optional.empty();
    }

    /** A follower that is registered: linked to a slot. */
    public static Optional<Follower> linked(Entity entity) {
        return of(entity).filter(f -> f.link().isPresent());
    }

    private Followers() {}
}
