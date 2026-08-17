package com.newhaven.gooddog;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.animal.Wolf;

/**
 * How a dog is referred to in player-facing messages. Most dogs are never named,
 * so an unnamed one reads as a plain "your dog" rather than the bare entity name
 * ("Wolf"). All message keys keep the name mid-sentence so the lowercase fallback
 * stays grammatical; a real custom name drops in just the same.
 */
final class DogNames {

    static Component of(Wolf dog) {
        return dog.hasCustomName() ? dog.getCustomName() : Component.translatable("gooddog.your_dog");
    }

    private DogNames() {}
}
