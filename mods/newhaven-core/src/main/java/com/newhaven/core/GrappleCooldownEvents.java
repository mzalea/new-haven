package com.newhaven.core;

import com.github.eterdelta.crittersandcompanions.extension.IGrapplingState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Server-authoritative throw cooldown for the Critters &amp; Companions grappling hook
 * ({@code crittersandcompanions:grappling_hook}). The mod's {@code GrapplingHookItem.use()} both throws a
 * new hook (when none is out) and reels an existing one in (when one is out) on the same right-click, and
 * ships no cadence limit — so it can be spammed to chain 16-block jumps. This charges a vanilla item
 * cooldown on each successful throw and rejects a throw while that cooldown runs; a reel-in never charges.
 *
 * <p>Wiring uses NeoForge's {@link PlayerInteractEvent.RightClickItem}, which fires on the server before
 * the item's {@code use()} runs, so cancelling it (setting {@link InteractionResult#FAIL}) rejects the
 * throw server-side rather than only hiding it on the client. Throw vs. reel-in is read from Critters &amp;
 * Companions' own {@link IGrapplingState} on the player (whether a hook is already out) — the same signal
 * the item itself branches on — so the two never get confused. The decision itself lives in the
 * Minecraft-free {@link GrappleCooldown} so it can be unit-tested.
 *
 * <p>Critters &amp; Companions is a {@code compileOnly} dependency (its {@code IGrapplingState} type is
 * needed to compile) provided by the mod at runtime; this handler is registered unconditionally but does
 * nothing unless the grappling-hook item is present, so it is a clean no-op when the mod is absent.
 */
public final class GrappleCooldownEvents {

    /** The Critters &amp; Companions grappling-hook item id we gate. */
    public static final ResourceLocation GRAPPLING_HOOK_ID =
            ResourceLocation.fromNamespaceAndPath("crittersandcompanions", "grappling_hook");

    private GrappleCooldownEvents() {}

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        Item item = stack.getItem();
        // Match by registry id so this file carries no hard reference to the item class.
        if (!GRAPPLING_HOOK_ID.equals(itemId(item))) {
            return;
        }

        boolean enabled = NewHavenCoreConfig.GRAPPLE_COOLDOWN_ENABLED.get();
        int ticks = NewHavenCoreConfig.GRAPPLE_COOLDOWN_TICKS.get();
        boolean hookAlreadyOut = hasHookOut(serverPlayer);
        boolean onCooldown = serverPlayer.getCooldowns().isOnCooldown(item);

        GrappleCooldown.Decision decision =
                GrappleCooldown.decide(enabled, ticks, hookAlreadyOut, onCooldown);

        if (decision.block) {
            // Reject the throw before the item runs: cancel the interaction server-side.
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        if (decision.charge) {
            serverPlayer.getCooldowns().addCooldown(item, ticks);
        }
    }

    private static ResourceLocation itemId(Item item) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
    }

    /**
     * True when the player currently has a thrown grappling hook out (so this right-click is a reel-in).
     * Reads Critters &amp; Companions' own {@link IGrapplingState} — the {@link Player} implements it at
     * runtime via the mod's mixin.
     */
    private static boolean hasHookOut(Player player) {
        return ((IGrapplingState) player).getHook() != null;
    }
}
