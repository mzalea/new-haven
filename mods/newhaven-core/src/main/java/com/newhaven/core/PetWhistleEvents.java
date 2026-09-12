package com.newhaven.core;

import com.newhaven.gooddog.DogRoster;
import com.newhaven.gooddog.DogSlot;
import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.HomeMarkerInteractions;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.PackRoster;
import com.newhaven.gooddog.PetCapRules;
import com.newhaven.gooddog.PetRoster;
import com.newhaven.gooddog.PetSlot;
import com.newhaven.gooddog.TameEvents;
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
import net.minecraft.world.phys.Vec3;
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
 *   <li><b>Bird scouting</b> → clear {@link BirdScoutRegistry}; bird remains active.</li>
 *   <li><b>Bird active (not scouting)</b> → deploy scout immediately.</li>
 *   <li><b>Bird sitting</b> → cap check; if cap free: activate + deploy scout.</li>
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

        if (BirdScoutEvents.BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(pet.getType()))) {
            handleBirdWhistle(player, pet);
        } else if (pet instanceof Wolf wolf) {
            handleWolfWhistle(player, wolf);
        } else if (pet instanceof Cat cat) {
            handleCatWhistle(player, cat);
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

    // ── Bird ──────────────────────────────────────────────────────────────────

    private static void handleBirdWhistle(ServerPlayer player, TamableAnimal bird) {
        if (!NewHavenCoreConfig.BIRD_SCOUT_ENABLED.get()) {
            player.displayClientMessage(
                    Component.literal("Bird scouting is disabled.").withStyle(ChatFormatting.GRAY), true);
            return;
        }

        // Adopt if the bird predates the mod. After adoption, fall through to deploy —
        // first whistle registers AND deploys (consistent with "whistle to deploy" doc).
        // If adoptPet forced the bird to sit (cap full), skip the deploy: it can't fly.
        if (bird.getData(ModAttachments.PET_ID).isEmpty()) {
            HomeMarkerInteractions.adoptPet(player, bird);
            player.displayClientMessage(
                    Component.translatable("gooddog.adopted", birdLabel(bird))
                            .withStyle(ChatFormatting.GREEN), true);
            if (bird.isOrderedToSit()) {
                return; // cap was full at adoption; bird parked, cannot deploy yet
            }
            // fall through — bird is active, deploy the scout now
        }

        // If perched on owner's head, launch first so it can move freely.
        if (bird.getVehicle() == player) {
            bird.stopRiding();
            Vec3 look = player.getLookAngle();
            bird.setDeltaMovement(look.x * 0.6, 0.3, look.z * 0.6);
            bird.hasImpulse = true;
        }

        boolean scouting = BirdScoutRegistry.activeOwner(bird.getUUID(),
                bird.level().getGameTime()) != null;

        if (scouting) {
            // Recall: stop the scout; bird stays active (following). Translation key name
            // is "recalled" not "parked" — the bird does not sit down on recall.
            BirdScoutRegistry.clear(bird.getUUID());
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_bird_recalled")
                            .withStyle(ChatFormatting.GRAY), true);
        } else {
            // Deploy: if sitting, activate first (cap-gated).
            if (bird.isOrderedToSit()) {
                DogRoster dogs = player.getData(ModAttachments.DOG_ROSTER);
                PetRoster pets = player.getData(ModAttachments.PET_ROSTER);
                if (PetCapRules.atActiveCap((int) dogs.countActive(), pets.countActive(),
                        GoodDogConfig.MAX_DOGS.get())) {
                    player.displayClientMessage(
                            Component.translatable("gooddog.active_cap_full", GoodDogConfig.MAX_DOGS.get())
                                    .withStyle(ChatFormatting.RED), true);
                    return;
                }
                bird.setOrderedToSit(false);
                // Sync slot active flag.
                Optional<UUID> petId = bird.getData(ModAttachments.PET_ID);
                petId.ifPresent(id -> pets.byId(id).ifPresent(slot ->
                        player.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot.activated()))));
            }
            long until = bird.level().getGameTime()
                    + NewHavenCoreConfig.BIRD_SCOUT_DEPLOY_DURATION_TICKS.get();
            BirdScoutRegistry.deploy(bird.getUUID(), player.getUUID(), until);
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_bird_scouting").withStyle(ChatFormatting.GREEN), true);
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** Find a Naturalist bird riding the player's head. Returns null if none found. */
    private static TamableAnimal perchedBird(ServerPlayer player) {
        for (Entity passenger : player.getPassengers()) {
            if (passenger instanceof TamableAnimal ta
                    && ta.isOwnedBy(player)
                    && BirdScoutEvents.BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(ta.getType()))) {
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
