package com.newhaven.followers;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Every line a player sees. The mod is server-side only, so there is no lang
 * file: text is built here as plain components. Calm and short, in the voice of
 * the season readouts. A follower's name sits mid-sentence so the "your dog"
 * fallback ({@link FollowerNames}) reads naturally.
 */
final class Text {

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

    static MutableComponent dismissPrompt(Component name) {
        return Component.literal("Set ").append(name).append(Component.literal(" free to be wild?"))
                .withStyle(ChatFormatting.YELLOW);
    }

    static MutableComponent dismissed(Component name) {
        return Component.literal("You set ").append(name).append(Component.literal(" free to be wild."))
                .withStyle(ChatFormatting.GRAY);
    }

    static MutableComponent kept(Component name) {
        return Component.literal("You keep ").append(name).append(Component.literal(" by your side."))
                .withStyle(ChatFormatting.GREEN);
    }

    static MutableComponent dismissExpired(Component name) {
        return Component.literal("The moment passed. Shear ").append(name)
                .append(Component.literal(" again to ask."))
                .withStyle(ChatFormatting.GRAY);
    }

    static MutableComponent migrated() {
        return Component.literal("Your dogs are with you.").withStyle(ChatFormatting.GREEN);
    }

    private Text() {}
}
