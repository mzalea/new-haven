package com.newhaven.followers;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/**
 * How a follower is referred to in messages. Most are never named, so an unnamed
 * one reads as "your dog" or "your horse" rather than the bare entity name.
 */
final class FollowerNames {

    static Component of(Mob mob) {
        if (mob.hasCustomName()) {
            return mob.getCustomName();
        }
        return Component.literal("your " + kind(mob));
    }

    static String kind(Mob mob) {
        EntityType<?> type = mob.getType();
        if (type == EntityType.WOLF) {
            return "dog";
        }
        if (type == EntityType.CAT) {
            return "cat";
        }
        if (type == EntityType.PARROT) {
            return "parrot";
        }
        if (type == EntityType.HORSE) {
            return "horse";
        }
        String path = EntityType.getKey(type).getPath();
        return path.contains("hedgehog") ? "hedgehog" : "pet";
    }

    private FollowerNames() {}
}
