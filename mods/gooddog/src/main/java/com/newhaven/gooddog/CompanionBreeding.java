package com.newhaven.gooddog;

import net.minecraft.world.entity.animal.Animal;

/**
 * Feed-no-breed policy. A registered companion — a Good Dog ({@link ModAttachments#DOG_ID})
 * or a tracked cat/bird ({@link ModAttachments#PET_ID}) — should heal when fed but never
 * enter love mode, so an owner can feed their companions freely without breeding them.
 * Untracked animals are unaffected.
 *
 * <p>The actual suppression is a mixin on {@code Animal.setInLove} ({@code AnimalLoveMixin});
 * this class holds the (testable) decision.
 */
public final class CompanionBreeding {

    /** True if love mode should be suppressed for this animal (config on + registered companion). */
    public static boolean suppressLove(Animal animal) {
        if (!GoodDogConfig.FEED_NO_BREED.get()) {
            return false;
        }
        return isRegisteredCompanion(animal);
    }

    /** A wolf with a DOG_ID or any tamable with a PET_ID is a tracked companion. */
    public static boolean isRegisteredCompanion(Animal animal) {
        return animal.getData(ModAttachments.DOG_ID).isPresent()
                || animal.getData(ModAttachments.PET_ID).isPresent();
    }

    private CompanionBreeding() {}
}
