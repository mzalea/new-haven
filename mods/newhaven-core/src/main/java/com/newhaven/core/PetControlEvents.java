package com.newhaven.core;

import com.newhaven.gooddog.DogRoster;
import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.HomeMarkerInteractions;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.PartyPets;
import com.newhaven.gooddog.PetCapRules;
import com.newhaven.gooddog.PetRoster;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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
 * Direct right-click control for the companions vanilla cannot sit-toggle on its own.
 *
 * <p>The {@code gooddog:pet_whistle} item was scrapped. Wolves and cats already sit via their
 * vanilla empty-hand right-click, which flows through {@code SitSyncEvents} for the active-cap
 * check and roster park/activate sync — so the whistle was redundant for them. This handler
 * restores the whistle's one unique job with the same empty-hand gesture: parking and calling
 * the companions vanilla does not fully cover.
 *
 * <ul>
 *   <li><b>Naturalist birds</b> — no vanilla sit-toggle while flying, and a plain toggle would
 *       not dismount a head-perched bird or stop its navigation. We intercept and run the full
 *       park/activate below.</li>
 *   <li><b>Other non-wolf party pets</b> ({@link PartyPets#isNonWolfPartyPet}, e.g. a
 *       {@code naturalist:hedgehog}) — park/activate against the shared cap, adopting first if
 *       the pet predates the mod, so tag members join and toggle without the whistle.</li>
 * </ul>
 *
 * <p>Two handlers are registered via {@link NewHavenCoreMod}:
 * <ul>
 *   <li>{@link #onEntityInteract} — empty main hand aimed directly at an owned tame pet.</li>
 *   <li>{@link #onRightClickItem} — empty main hand right-click-air when a bird is perched on
 *       the player's head (targeting a passenger is unreliable in first-person).</li>
 * </ul>
 *
 * <p>Wolves and cats are deliberately left to vanilla here so we never double-toggle their sit.
 * Feeding, breeding, taming, and the Home Marker all require an item in hand, so gating on an
 * empty main hand keeps this gesture clear of those vanilla interactions.
 */
public final class PetControlEvents {

    private PetControlEvents() {}

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!event.getItemStack().isEmpty()) {
            return; // an item in hand means feed / breed / tame / home-marker — never our gesture
        }
        if (!(event.getTarget() instanceof TamableAnimal pet) || !pet.isTame()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || !pet.isOwnedBy(player)) {
            return;
        }
        // Wolves and cats already sit-toggle via vanilla empty-hand right-click (cap-gated and
        // roster-synced through SitSyncEvents). Leave them to vanilla so we do not double-toggle.
        if (pet instanceof Wolf || pet instanceof Cat) {
            return;
        }
        if (!PartyPets.isNonWolfPartyPet(pet)) {
            return; // some other tameable (parrot, mod animal) we do not manage
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        toggle(player, pet);
    }

    /**
     * Right-click-air fallback: fires when the player clicks without hitting any entity.
     * If a Naturalist bird owned by the player is riding their head, treat it as the target
     * (a head-perched passenger cannot be reliably aimed at in first-person).
     */
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!event.getItemStack().isEmpty()) {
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
        toggle(player, bird);
    }

    // ── Park / activate toggle ──────────────────────────────────────────────────

    /**
     * Adopt-then-toggle for a non-wolf party pet (bird, hedgehog, …). First interaction adopts a
     * pet tamed before the mod (fresh tames auto-register on tame). An active pet parks (sits); a
     * parked pet activates against the shared cap and stands up. SitSyncEvents also guards the
     * activation and emits the cap-full message, so this is belt-and-suspenders.
     */
    private static void toggle(ServerPlayer player, TamableAnimal pet) {
        boolean isBird = BirdAmbientEvents.BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(pet.getType()));

        if (pet.getData(ModAttachments.PET_ID).isEmpty()) {
            HomeMarkerInteractions.adoptPet(player, pet);
            player.displayClientMessage(
                    Component.translatable("gooddog.adopted", label(pet)).withStyle(ChatFormatting.GREEN), true);
            return;
        }

        PetRoster pets = player.getData(ModAttachments.PET_ROSTER);
        if (!pet.isOrderedToSit()) {
            // Active → park.
            if (isBird) {
                pet.stopRiding();
                pet.getNavigation().stop();
            }
            pet.setOrderedToSit(true);
            pet.setTarget(null);
            pet.getData(ModAttachments.PET_ID).flatMap(pets::byId).ifPresent(slot ->
                    player.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot.parked())));
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_parked", label(pet)).withStyle(ChatFormatting.GRAY), true);
        } else {
            // Parked → activate (cap-gated).
            DogRoster dogs = player.getData(ModAttachments.DOG_ROSTER);
            if (PetCapRules.atActiveCap((int) dogs.countActive(), pets.countActive(),
                    GoodDogConfig.MAX_DOGS.get())) {
                player.displayClientMessage(
                        Component.translatable("gooddog.active_cap_full", GoodDogConfig.MAX_DOGS.get())
                                .withStyle(ChatFormatting.RED), true);
                return;
            }
            pet.setOrderedToSit(false);
            if (pet.isOrderedToSit()) {
                return; // SitSyncEvents refused (cap raced full); leave parked
            }
            pet.setTarget(null);
            Optional<UUID> petId = pet.getData(ModAttachments.PET_ID);
            petId.ifPresent(id -> pets.byId(id).ifPresent(slot ->
                    player.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot.activated()))));
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_called", label(pet)).withStyle(ChatFormatting.GREEN), true);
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

    private static String label(TamableAnimal pet) {
        return pet.hasCustomName() ? pet.getCustomName().getString() : "your companion";
    }
}
