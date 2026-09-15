package com.newhaven.core;

import com.newhaven.gooddog.DogRoster;
import com.newhaven.gooddog.DogSlot;
import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.HomeMarkerInteractions;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.PackRoster;
import com.newhaven.gooddog.PartyPets;
import com.newhaven.gooddog.PetCapRules;
import com.newhaven.gooddog.PetRoster;
import com.newhaven.gooddog.PetSlot;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Handles right-clicking the Pet Whistle ({@code gooddog:pet_whistle}).
 * Two event handlers are registered via {@link NewHavenCoreMod}:
 *
 * <ul>
 *   <li>{@link #onEntityInteract} — whistle aimed directly at an owned tame animal.</li>
 *   <li>{@link #onRightClickItem} — whistle right-click-air when a bird is perched on
 *       the player's head (targeting a passenger is unreliable in first-person).</li>
 * </ul>
 *
 * <h3>Toggle semantics</h3>
 * <ul>
 *   <li><b>Wolf / cat standing</b> → park (sit); slot marked inactive; sound plays.</li>
 *   <li><b>Wolf / cat sitting</b> → cap check; if cap free: activate (stand) + slot marked active.</li>
 *   <li><b>Bird active</b> → park (sit); it stops flying.</li>
 *   <li><b>Bird sitting</b> → cap check; if cap free: activate (it flies around again).</li>
 * </ul>
 *
 * <h3>Adoption</h3>
 * Whistling an owned tame animal that has no roster entry (tamed before the mod was
 * installed) registers it first, then applies the toggle above.
 */
public final class PetWhistleEvents {

    private static final ResourceLocation PET_WHISTLE =
            ResourceLocation.fromNamespaceAndPath("gooddog", "pet_whistle");

    private PetWhistleEvents() {}

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        ItemStack held = event.getItemStack();
        if (held.isEmpty() || !PET_WHISTLE.equals(BuiltInRegistries.ITEM.getKey(held.getItem()))) {
            return;
        }
        if (!(event.getTarget() instanceof TamableAnimal pet) || !pet.isTame()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (!pet.isOwnedBy(player)) {
            player.displayClientMessage(
                    Component.translatable("gooddog.not_yours").withStyle(ChatFormatting.RED), true);
            return;
        }

        if (BirdAmbientEvents.BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(pet.getType()))) {
            handleBirdWhistle(player, pet);
        } else if (pet instanceof Wolf wolf) {
            handleWolfWhistle(player, wolf);
        } else if (pet instanceof Cat cat) {
            handleCatWhistle(player, cat);
        } else if (PartyPets.isPartyPet(pet)) {
            // Party pet with no specialized trick (e.g. hedgehog): give it the same
            // follow/stay toggle + adoption as a cat, so it still joins the party.
            handleGenericWhistle(player, pet);
        } else {
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_no_trick").withStyle(ChatFormatting.GRAY), true);
        }
    }

    /**
     * Right-click-air fallback: fires when the player clicks without hitting any entity.
     * If a Naturalist bird owned by the player is riding their head, treat it as a whistle target.
     */
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        ItemStack held = event.getItemStack();
        if (held.isEmpty() || !PET_WHISTLE.equals(BuiltInRegistries.ITEM.getKey(held.getItem()))) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        TamableAnimal bird = perchedBird(player);
        if (bird == null) {
            return;
        }
        event.setCanceled(true);
        handleBirdWhistle(player, bird);
    }

    // ── Wolf ──────────────────────────────────────────────────────────────────

    private static void handleWolfWhistle(ServerPlayer player, Wolf wolf) {
        // Adopt if the wolf predates the mod.
        if (wolf.getData(ModAttachments.DOG_ID).isEmpty()) {
            PackRoster.registerOnTame(player, wolf);
            player.displayClientMessage(
                    Component.translatable("gooddog.adopted", wolfLabel(wolf))
                            .withStyle(ChatFormatting.GREEN), true);
            return;
        }

        Optional<UUID> dogId = wolf.getData(ModAttachments.DOG_ID);
        DogRoster dogs = player.getData(ModAttachments.DOG_ROSTER);

        if (!wolf.isOrderedToSit()) {
            // Standing → park.
            wolf.setOrderedToSit(true);
            wolf.setTarget(null);
            dogId.ifPresent(id -> dogs.byId(id).ifPresent(slot ->
                    player.setData(ModAttachments.DOG_ROSTER, dogs.withSlot(slot.parked()))));
            playWolfSound(wolf, 0.5F, 1.0F);
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_parked", wolfLabel(wolf))
                            .withStyle(ChatFormatting.GRAY), true);
        } else {
            // Sitting → activate (cap-gated).
            PetRoster pets = player.getData(ModAttachments.PET_ROSTER);
            if (PetCapRules.atActiveCap((int) dogs.countActive(), pets.countActive(),
                    GoodDogConfig.MAX_DOGS.get())) {
                player.displayClientMessage(
                        Component.translatable("gooddog.active_cap_full", GoodDogConfig.MAX_DOGS.get())
                                .withStyle(ChatFormatting.RED), true);
                return;
            }
            wolf.setOrderedToSit(false);
            wolf.setTarget(null);
            dogId.ifPresent(id -> dogs.byId(id).ifPresent(slot ->
                    player.setData(ModAttachments.DOG_ROSTER, dogs.withSlot(slot.activated()))));
            playWolfSound(wolf, 0.8F, 1.2F);
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_called", wolfLabel(wolf))
                            .withStyle(ChatFormatting.GREEN), true);
        }
    }

    private static void playWolfSound(Wolf wolf, float volume, float pitch) {
        if (wolf.level() instanceof ServerLevel level) {
            level.playSound(null, wolf.getX(), wolf.getY(), wolf.getZ(),
                    SoundEvents.WOLF_WHINE, SoundSource.NEUTRAL, volume, pitch);
        }
    }

    // ── Cat ───────────────────────────────────────────────────────────────────

    private static void handleCatWhistle(ServerPlayer player, Cat cat) {
        // Adopt if the cat predates the mod.
        if (cat.getData(ModAttachments.PET_ID).isEmpty()) {
            HomeMarkerInteractions.adoptPet(player, cat);
            player.displayClientMessage(
                    Component.translatable("gooddog.adopted", catLabel(cat))
                            .withStyle(ChatFormatting.GREEN), true);
            return;
        }

        Optional<UUID> petId = cat.getData(ModAttachments.PET_ID);
        PetRoster pets = player.getData(ModAttachments.PET_ROSTER);

        if (!cat.isOrderedToSit()) {
            // Standing → park.
            cat.setOrderedToSit(true);
            cat.setTarget(null);
            petId.ifPresent(id -> pets.byId(id).ifPresent(slot ->
                    player.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot.parked()))));
            playCatSound(cat, 0.5F, 1.0F);
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_parked", catLabel(cat))
                            .withStyle(ChatFormatting.GRAY), true);
        } else {
            // Sitting → activate (cap-gated).
            DogRoster dogs = player.getData(ModAttachments.DOG_ROSTER);
            if (PetCapRules.atActiveCap((int) dogs.countActive(), pets.countActive(),
                    GoodDogConfig.MAX_DOGS.get())) {
                player.displayClientMessage(
                        Component.translatable("gooddog.active_cap_full", GoodDogConfig.MAX_DOGS.get())
                                .withStyle(ChatFormatting.RED), true);
                return;
            }
            cat.setOrderedToSit(false);
            cat.setTarget(null);
            petId.ifPresent(id -> pets.byId(id).ifPresent(slot ->
                    player.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot.activated()))));
            playCatSound(cat, 0.8F, 1.2F);
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_called", catLabel(cat))
                            .withStyle(ChatFormatting.GREEN), true);
        }
    }

    private static void playCatSound(Cat cat, float volume, float pitch) {
        if (cat.level() instanceof ServerLevel level) {
            level.playSound(null, cat.getX(), cat.getY(), cat.getZ(),
                    SoundEvents.CAT_PURR, SoundSource.NEUTRAL, volume, pitch);
        }
    }

    // ── Generic party pet (no specialized trick) ────────────────────────────────

    /**
     * Follow/stay toggle for a {@code gooddog:party_pets} member that has no species-specific
     * trick (e.g. hedgehog). Mirrors {@link #handleCatWhistle} — adopt on first whistle, then
     * park/activate against the shared cap — so tag members join and toggle the party without
     * hitting the {@code whistle_no_trick} dead end. No trick sound; confirms membership only.
     */
    private static void handleGenericWhistle(ServerPlayer player, TamableAnimal pet) {
        // Adopt if it predates the mod or was tamed outside AnimalTameEvent (e.g. hedgehogs).
        if (pet.getData(ModAttachments.PET_ID).isEmpty()) {
            HomeMarkerInteractions.adoptPet(player, pet);
            player.displayClientMessage(
                    Component.translatable("gooddog.adopted", petLabel(pet))
                            .withStyle(ChatFormatting.GREEN), true);
            return;
        }

        Optional<UUID> petId = pet.getData(ModAttachments.PET_ID);
        PetRoster pets = player.getData(ModAttachments.PET_ROSTER);

        if (!pet.isOrderedToSit()) {
            // Standing → park.
            pet.setOrderedToSit(true);
            pet.setTarget(null);
            petId.ifPresent(id -> pets.byId(id).ifPresent(slot ->
                    player.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot.parked()))));
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_parked", petLabel(pet))
                            .withStyle(ChatFormatting.GRAY), true);
        } else {
            // Sitting → activate (cap-gated).
            DogRoster dogs = player.getData(ModAttachments.DOG_ROSTER);
            if (PetCapRules.atActiveCap((int) dogs.countActive(), pets.countActive(),
                    GoodDogConfig.MAX_DOGS.get())) {
                player.displayClientMessage(
                        Component.translatable("gooddog.active_cap_full", GoodDogConfig.MAX_DOGS.get())
                                .withStyle(ChatFormatting.RED), true);
                return;
            }
            pet.setOrderedToSit(false);
            pet.setTarget(null);
            petId.ifPresent(id -> pets.byId(id).ifPresent(slot ->
                    player.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot.activated()))));
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_called", petLabel(pet))
                            .withStyle(ChatFormatting.GREEN), true);
        }
    }

    private static String petLabel(TamableAnimal pet) {
        return pet.hasCustomName() ? pet.getCustomName().getString() : "your companion";
    }

    // ── Bird ──────────────────────────────────────────────────────────────────

    private static void handleBirdWhistle(ServerPlayer player, TamableAnimal bird) {
        // First whistle adopts (registers the bird as a companion), then applies the toggle below.
        if (bird.getData(ModAttachments.PET_ID).isEmpty()) {
            HomeMarkerInteractions.adoptPet(player, bird);
            player.displayClientMessage(
                    Component.translatable("gooddog.adopted", birdLabel(bird))
                            .withStyle(ChatFormatting.GREEN), true);
            return;
        }

        PetRoster pets = player.getData(ModAttachments.PET_ROSTER);
        if (!bird.isOrderedToSit()) {
            // Active (flying) → park. Matches cats/dogs; the ambient flight goal stands down while sitting.
            bird.stopRiding();
            bird.setOrderedToSit(true);
            bird.getNavigation().stop();
            bird.setTarget(null);
            bird.getData(ModAttachments.PET_ID).flatMap(pets::byId).ifPresent(slot ->
                    player.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot.parked())));
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_parked", birdLabel(bird))
                            .withStyle(ChatFormatting.GRAY), true);
        } else {
            // Sitting → activate (cap-gated); it flies around the owner again.
            DogRoster dogs = player.getData(ModAttachments.DOG_ROSTER);
            if (PetCapRules.atActiveCap((int) dogs.countActive(), pets.countActive(),
                    GoodDogConfig.MAX_DOGS.get())) {
                player.displayClientMessage(
                        Component.translatable("gooddog.active_cap_full", GoodDogConfig.MAX_DOGS.get())
                                .withStyle(ChatFormatting.RED), true);
                return;
            }
            bird.setOrderedToSit(false);
            if (bird.isOrderedToSit()) return;
            Optional<UUID> petId = bird.getData(ModAttachments.PET_ID);
            petId.ifPresent(id -> pets.byId(id).ifPresent(slot ->
                    player.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot.activated()))));
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_called", birdLabel(bird))
                            .withStyle(ChatFormatting.GREEN), true);
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** Find a Naturalist bird riding the player's head. Returns null if none found. */
    private static TamableAnimal perchedBird(ServerPlayer player) {
        for (Entity passenger : player.getPassengers()) {
            if (passenger instanceof TamableAnimal ta
                    && ta.isOwnedBy(player)
                    && BirdAmbientEvents.BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(ta.getType()))) {
                return ta;
            }
        }
        return null;
    }

    private static String wolfLabel(Wolf wolf) {
        return wolf.hasCustomName() ? wolf.getCustomName().getString() : "your dog";
    }

    private static String catLabel(Cat cat) {
        return cat.hasCustomName() ? cat.getCustomName().getString() : "your cat";
    }

    private static String birdLabel(TamableAnimal bird) {
        return bird.hasCustomName() ? bird.getCustomName().getString() : "your bird";
    }
}
