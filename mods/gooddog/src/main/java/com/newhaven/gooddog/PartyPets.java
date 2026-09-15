package com.newhaven.gooddog;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;

/**
 * Data-driven eligibility for the companion party. Membership is defined by the
 * {@code gooddog:party_pets} entity_type tag
 * ({@code data/gooddog/tags/entity_type/party_pets.json}) rather than hardcoded
 * species, so modpack authors can opt additional tameables in without a code change.
 *
 * <p>The tag seeds the historical set — {@code minecraft:wolf}, {@code minecraft:cat},
 * {@code naturalist:bird} — plus {@code naturalist:hedgehog}. Modded entries are
 * {@code required:false} so the tag still loads when those mods are absent.
 *
 * <p>Wolves keep their own pack/runaway machinery ({@link PackRoster},
 * {@link RunawayEvents}); the tag is the eligibility gate for the shared
 * non-wolf companion roster ({@link ModAttachments#PET_ROSTER}).
 */
public final class PartyPets {

    /** The eligibility tag. Members may join the party + roster systems. */
    public static final TagKey<EntityType<?>> PARTY_PETS =
            TagKey.create(Registries.ENTITY_TYPE, GoodDogMod.rl("party_pets"));

    /** True if the entity's type is in {@link #PARTY_PETS}. */
    public static boolean isPartyPet(Entity entity) {
        return entity.getType().is(PARTY_PETS);
    }

    /**
     * True for a non-wolf party pet: a {@link TamableAnimal} whose type is in
     * {@link #PARTY_PETS}. Wolves are excluded — they run on the separate pack roster.
     */
    public static boolean isNonWolfPartyPet(Entity entity) {
        return entity instanceof TamableAnimal
                && !(entity instanceof net.minecraft.world.entity.animal.Wolf)
                && entity.getType().is(PARTY_PETS);
    }

    private PartyPets() {}
}
