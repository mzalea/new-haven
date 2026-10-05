package com.newhaven.followers;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class Interactions {

    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND
                || !player.isSecondaryUseActive()
                || !event.getItemStack().isEmpty()) {
            return;
        }
        Follower f = Followers.owned(event.getTarget()).filter(x -> x.isOwnedBy(player)).orElse(null);
        if (f == null) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!(player instanceof ServerPlayer owner)) {
            return;
        }
        if (Party.inParty(owner, f.mob())) {
            Party.stay(owner, f);
        } else if (Party.join(owner, f) == Party.Join.FULL) {
            owner.displayClientMessage(Text.partyFull(Party.count(owner), Party.cap()), true);
        }
    }

    private Interactions() {}
}
