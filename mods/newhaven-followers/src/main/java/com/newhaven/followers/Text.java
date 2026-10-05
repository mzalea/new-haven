package com.newhaven.followers;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

final class Text {

    static Component name(Mob mob) {
        if (mob.hasCustomName()) {
            return mob.getCustomName();
        }
        EntityType<?> type = mob.getType();
        String kind = type == EntityType.WOLF ? "dog"
                : type == EntityType.CAT ? "cat"
                : type == EntityType.PARROT ? "parrot"
                : type == EntityType.HORSE ? "horse"
                : EntityType.getKey(type).getPath().contains("hedgehog") ? "hedgehog"
                : "pet";
        return Component.literal("your " + kind);
    }

    static MutableComponent joinedParty(Component name, int party, int cap) {
        return Component.empty().append(name)
                .append(Component.literal(" joins your party (" + party + "/" + cap + ")."))
                .withStyle(ChatFormatting.GREEN);
    }

    static MutableComponent staysHere(Component name, int cap) {
        return Component.literal("Your party is full (" + cap + "). ").append(name)
                .append(Component.literal(" will stay here."))
                .withStyle(ChatFormatting.YELLOW);
    }

    static MutableComponent partyFull(int party, int cap) {
        return Component.literal("Your party is full (" + party + "/" + cap + "). Ask one to stay first.")
                .withStyle(ChatFormatting.RED);
    }

    static MutableComponent willStay(Component name) {
        return Component.empty().append(name).append(Component.literal(" will stay here."))
                .withStyle(ChatFormatting.YELLOW);
    }

    static MutableComponent ranAway(Component name) {
        return Component.literal("Badly hurt, ").append(name).append(Component.literal(" ran home."))
                .withStyle(ChatFormatting.GOLD);
    }

    static MutableComponent ranAwayNoBed(Component name) {
        return Component.literal("Badly hurt, ").append(name)
                .append(Component.literal(" ran off. Sleep in a bed and they'll come home the next morning."))
                .withStyle(ChatFormatting.GOLD);
    }

    static MutableComponent cameHome(Component name) {
        return Component.literal("At first light, ").append(name)
                .append(Component.literal(" crept home weak and hungry. Feed them up."))
                .withStyle(ChatFormatting.GREEN);
    }

    private Text() {}
}
