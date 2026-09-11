package com.newhaven.core;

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
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Handles right-clicking the Pet Whistle ({@code gooddog:pet_whistle}) on a tamed companion.
 * Registered by {@link NewHavenCoreMod}. Identified by resource key string — no compile-time
 * dependency on the gooddog mod.
 *
 * <ul>
 *   <li><b>Naturalist bird</b> — deploys the bird scout (replaces {@code /scout}). Launches
 *       the bird off the owner's head if it is perched there, then arms a scan window in
 *       {@link BirdScoutRegistry}.</li>
 *   <li><b>Wolf / Good Dog</b> — stands the wolf up and plays a bark, calling it to follow.</li>
 *   <li><b>Cat</b> — stands the cat up and plays a purr, calling it to follow.</li>
 *   <li><b>Unknown species</b> — gives actionbar feedback; no effect.</li>
 *   <li><b>Not the owner</b> — refused with a message, no effect.</li>
 * </ul>
 *
 * The event is always canceled (SUCCESS) when the whistle fires, so vanilla item use and
 * vanilla entity interaction do not also run. Interaction failures (wrong owner, unknown)
 * are also canceled to prevent feeding/interaction side-effects.
 */
public final class PetWhistleEvents {

    private static final ResourceLocation PET_WHISTLE =
            ResourceLocation.fromNamespaceAndPath("gooddog", "pet_whistle");

    private PetWhistleEvents() {}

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

        // Always cancel when whistle is aimed at a tame animal — prevent vanilla interaction.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (!pet.isOwnedBy(player)) {
            player.displayClientMessage(
                    Component.translatable("gooddog.not_yours").withStyle(ChatFormatting.RED), true);
            return;
        }

        if (BirdScoutEvents.BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(pet.getType()))) {
            deployBirdScout(player, pet);
        } else if (pet instanceof Wolf wolf) {
            callWolf(player, wolf);
        } else if (pet instanceof Cat cat) {
            callCat(player, cat);
        } else {
            player.displayClientMessage(
                    Component.translatable("gooddog.whistle_no_trick").withStyle(ChatFormatting.GRAY), true);
        }
    }

    private static void deployBirdScout(ServerPlayer player, TamableAnimal bird) {
        if (!NewHavenCoreConfig.BIRD_SCOUT_ENABLED.get()) {
            player.displayClientMessage(
                    Component.literal("Bird scouting is disabled.").withStyle(ChatFormatting.GRAY), true);
            return;
        }

        // If the bird is perched on the owner's head, launch it off first.
        if (bird.getVehicle() == player) {
            bird.stopRiding();
        }
        bird.setOrderedToSit(false);
        Vec3 look = player.getLookAngle();
        bird.setDeltaMovement(look.x * 0.6, 0.3, look.z * 0.6);
        bird.hasImpulse = true;

        long until = bird.level().getGameTime()
                + NewHavenCoreConfig.BIRD_SCOUT_DEPLOY_DURATION_TICKS.get();
        BirdScoutRegistry.deploy(bird.getUUID(), player.getUUID(), until);
        player.displayClientMessage(
                Component.translatable("gooddog.whistle_bird_scouting").withStyle(ChatFormatting.GREEN), true);
    }

    private static void callWolf(ServerPlayer player, Wolf wolf) {
        wolf.setOrderedToSit(false);
        if (wolf.level() instanceof ServerLevel level) {
            level.playSound(null, wolf.getX(), wolf.getY(), wolf.getZ(),
                    SoundEvents.WOLF_WHINE, SoundSource.NEUTRAL, 0.8F, 1.0F);
        }
        player.displayClientMessage(
                Component.translatable("gooddog.whistle_called", wolfLabel(wolf))
                        .withStyle(ChatFormatting.GREEN), true);
    }

    private static void callCat(ServerPlayer player, Cat cat) {
        cat.setOrderedToSit(false);
        if (cat.level() instanceof ServerLevel level) {
            level.playSound(null, cat.getX(), cat.getY(), cat.getZ(),
                    SoundEvents.CAT_PURR, SoundSource.NEUTRAL, 0.8F, 1.0F);
        }
        player.displayClientMessage(
                Component.translatable("gooddog.whistle_called", catLabel(cat))
                        .withStyle(ChatFormatting.GREEN), true);
    }

    private static String wolfLabel(Wolf wolf) {
        return wolf.hasCustomName() ? wolf.getCustomName().getString() : "your dog";
    }

    private static String catLabel(Cat cat) {
        return cat.hasCustomName() ? cat.getCustomName().getString() : "your cat";
    }
}
