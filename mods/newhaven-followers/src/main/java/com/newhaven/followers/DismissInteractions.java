package com.newhaven.followers;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Shears on your own follower dismiss it back to the wild. The first shear opens
 * a clickable confirm ([Set free] / [Keep]); clicking either resolves it, or a
 * second shear within the window also confirms. Claimed on both sides so vanilla
 * shearing (which strips wolf armor) never fires on a follower.
 */
@EventBusSubscriber(modid = NewHavenFollowersMod.MOD_ID)
public final class DismissInteractions {

    /** owner UUID → the follower they were asked to dismiss + the tick the prompt lapses. In-memory only. */
    private record Armed(UUID entityId, Component name, long expires) {}

    private static final Map<UUID, Armed> DISMISS_ARMED = new ConcurrentHashMap<>();
    private static final long CONFIRM_TICKS = 200; // 10 s to answer the prompt

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().is(Items.SHEARS)) {
            return;
        }
        Follower f = Followers.linked(event.getTarget()).orElse(null);
        if (f == null || !f.isOwnedBy(player)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (player instanceof ServerPlayer owner) {
            armDismiss(owner, f);
        }
    }

    private static void armDismiss(ServerPlayer owner, Follower f) {
        long now = f.mob().level().getGameTime();
        Armed armed = DISMISS_ARMED.get(owner.getUUID());
        if (armed != null && armed.entityId().equals(f.mob().getUUID()) && now <= armed.expires()) {
            confirmDismiss(owner);
            return;
        }
        Component name = FollowerNames.of(f.mob());
        DISMISS_ARMED.put(owner.getUUID(), new Armed(f.mob().getUUID(), name, now + CONFIRM_TICKS));
        Component yes = Component.literal("[ Set free ]").withStyle(style -> style
                .withColor(ChatFormatting.GREEN).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/followers dismiss confirm"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.literal("Send it back to the wild"))));
        Component keep = Component.literal("[ Keep ]").withStyle(style -> style
                .withColor(ChatFormatting.RED)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/followers dismiss keep"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Keep it"))));
        owner.sendSystemMessage(Text.dismissPrompt(name)
                .append(Component.literal("  ")).append(yes)
                .append(Component.literal(" ")).append(keep));
    }

    /** [Set free] click (or a confirming second shear). True if a follower was dismissed. */
    static boolean confirmDismiss(ServerPlayer owner) {
        Armed armed = DISMISS_ARMED.remove(owner.getUUID());
        if (armed == null) {
            return false;
        }
        if (owner.level().getGameTime() > armed.expires()) {
            owner.displayClientMessage(Text.dismissExpired(armed.name()), false);
            return false;
        }
        Follower f = Followers.linked(owner.serverLevel().getEntity(armed.entityId())).orElse(null);
        if (f != null && f.isOwnedBy(owner)) {
            Component name = FollowerNames.of(f.mob());
            Roster.dismissToWild(owner, f);
            owner.sendSystemMessage(Text.dismissed(name));
            return true;
        }
        return false;
    }

    /** [Keep] click: clears the prompt, the follower stays. */
    static void keepFollower(ServerPlayer owner) {
        Armed armed = DISMISS_ARMED.remove(owner.getUUID());
        Component name = armed != null ? armed.name() : Component.literal("your pet");
        owner.sendSystemMessage(Text.kept(name));
    }

    private DismissInteractions() {}
}
