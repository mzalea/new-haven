package com.newhaven.followers;

import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;

public final class Followers {

    public static final TagKey<EntityType<?>> PARTY_MEMBERS =
            TagKey.create(Registries.ENTITY_TYPE, NewHavenFollowersMod.rl("party_members"));

    public static Optional<Follower> of(Entity entity) {
        if (entity instanceof Mob mob && mob.getType().is(PARTY_MEMBERS)
                && (mob instanceof TamableAnimal || mob instanceof AbstractHorse)) {
            return Optional.of(new Follower(mob));
        }
        return Optional.empty();
    }

    public static Optional<Follower> owned(Entity entity) {
        return of(entity).filter(f -> f.isTamed() && f.ownerUuid().isPresent());
    }

    private Followers() {}
}
