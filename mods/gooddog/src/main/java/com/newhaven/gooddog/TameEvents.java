package com.newhaven.gooddog;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.AnimalTameEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Every wolf a player tames auto-joins their pack as a tracked Good Dog — up to
 * the cap. Taming an over-cap wolf is refused: the tame is canceled so the wolf
 * stays wild, and the player is told their pack is full. Registration/cap logic
 * lives in {@link PackRoster}; this is just the vanilla-taming hook.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class TameEvents {

    /**
     * Don't waste bones on a full pack. Vanilla eats the bone <em>before</em>
     * {@link AnimalTameEvent} fires, so a refused over-cap tame would still burn
     * the bone. Here we intercept the feed itself: if the pack is already at the
     * cap, cancel the interaction before vanilla consumes anything and say why.
     */
    @SubscribeEvent
    public static void onFeedWildWolf(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getTarget() instanceof Wolf wolf) || wolf.isTame()
                || !(event.getEntity() instanceof ServerPlayer owner)
                || !event.getItemStack().is(Items.BONE)) {
            return;
        }
        DogRoster roster = owner.getData(ModAttachments.DOG_ROSTER);
        if (PackRules.isFull(roster.count(), GoodDogConfig.MAX_DOGS.get())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS); // consume the click, not the bone
            owner.displayClientMessage(Component.translatable(
                    "gooddog.pack_full", GoodDogConfig.MAX_DOGS.get())
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    @SubscribeEvent
    public static void onTame(AnimalTameEvent event) {
        if (!(event.getAnimal() instanceof Wolf dog)
                || !(event.getTamer() instanceof ServerPlayer owner)) {
            return;
        }
        switch (PackRoster.registerOnTame(owner, dog)) {
            case REGISTERED -> owner.displayClientMessage(Component.translatable(
                    "gooddog.joined", DogNames.of(dog),
                    owner.getData(ModAttachments.DOG_ROSTER).count(),
                    GoodDogConfig.MAX_DOGS.get()).withStyle(ChatFormatting.GREEN), true);
            case PACK_FULL -> {
                event.setCanceled(true); // wolf stays wild
                owner.displayClientMessage(Component.translatable(
                        "gooddog.pack_full", GoodDogConfig.MAX_DOGS.get())
                        .withStyle(ChatFormatting.RED), true);
            }
            default -> { }
        }
    }

    private TameEvents() {}
}
