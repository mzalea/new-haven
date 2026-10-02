package com.newhaven.followers;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Sneak and right-click your own follower with an empty hand to switch it between
 * walking with you and staying where it is. Plain right-click stays vanilla (sit
 * and stand, mount a horse). Claimed on both sides so the vanilla sneak-click
 * action (sitting, a horse's inventory) doesn't also fire.
 */
@EventBusSubscriber(modid = NewHavenFollowersMod.MOD_ID)
public final class ModeInteractions {

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND
                || !player.isSecondaryUseActive()
                || !event.getItemStack().isEmpty()) {
            return;
        }
        Follower f = Followers.linked(event.getTarget()).orElse(null);
        if (f == null || !f.isOwnedBy(player)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (player instanceof ServerPlayer owner) {
            FollowerMode current = f.link().map(FollowerLink::mode).orElse(FollowerMode.STAY);
            Roster.setMode(owner, f, current == FollowerMode.PARTY ? FollowerMode.STAY : FollowerMode.PARTY);
        }
    }

    private ModeInteractions() {}
}
