package com.newhaven.core.gametest;

import com.mojang.authlib.GameProfile;
import com.newhaven.core.GrappleCooldownEvents;
import com.newhaven.core.NewHavenCoreConfig;
import com.newhaven.core.NewHavenCoreMod;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Integration gate for the grappling-hook throw cooldown against a real {@link ServerPlayer} and the real
 * Critters &amp; Companions {@code grappling_hook} item — the parts the pure {@code GrappleCooldownTest}
 * can't reach: the live {@code getCooldowns()} timer and the {@link GrappleCooldownEvents} right-click
 * handler's throw/reel-in branch. Kept in a NEW class so it never touches {@code NewHavenCoreGameTests}.
 *
 * <p>Each test drives the same {@link PlayerInteractEvent.RightClickItem} the server fires on a right-click
 * straight through the handler (as the boat-voyage tests drive {@code onEntityMount}), so it exercises the
 * exact block/charge decision without needing the client to actually right-click.
 */
@net.neoforged.neoforge.gametest.GameTestHolder(NewHavenCoreMod.MOD_ID)
// Reuse NewHavenCoreGameTests' shipped arena NBT (data/newhaven_core/structure/newhavencoregametests.arena.nbt)
// instead of duplicating it: disable the per-class name prefix so the fully-qualified template resolves.
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public class GrappleCooldownGameTests {

    /**
     * A successful throw puts the item on cooldown; a second immediate throw is blocked; after the
     * configured ticks elapse the throw is allowed again. Emits the before/after throw-cadence table.
     */
    @GameTest(template = "newhavencoregametests.arena")
    public void throwChargesCooldownAndGatesRepeats(GameTestHelper helper) {
        // Guard the assertions to the shipped defaults so a config edit can't quietly weaken the gate.
        helper.assertTrue(NewHavenCoreConfig.GRAPPLE_COOLDOWN_ENABLED.get(),
                "this gate assumes the cooldown is enabled (the shipped default)");
        int ticks = NewHavenCoreConfig.GRAPPLE_COOLDOWN_TICKS.get();
        helper.assertTrue(ticks > 0, "this gate assumes a positive cooldown (the shipped default)");

        ServerPlayer player = fakePlayer(helper, "grapple");
        Item hook = grapplingHook(helper);

        // Give the player a grappling hook in the main hand and clear any prior cooldown.
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(hook));
        player.getCooldowns().removeCooldown(hook);
        helper.assertFalse(player.getCooldowns().isOnCooldown(hook), "start with no cooldown");

        // First throw: not blocked, and it charges the cooldown.
        PlayerInteractEvent.RightClickItem firstThrow = rightClick(player);
        GrappleCooldownEvents.onRightClickItem(firstThrow);
        helper.assertFalse(firstThrow.isCanceled(), "a first throw off cooldown must be allowed");
        helper.assertTrue(player.getCooldowns().isOnCooldown(hook),
                "a successful throw must put the grappling hook on cooldown");

        // Second immediate throw: blocked, and it does NOT re-charge (still the same cooldown).
        PlayerInteractEvent.RightClickItem secondThrow = rightClick(player);
        GrappleCooldownEvents.onRightClickItem(secondThrow);
        helper.assertTrue(secondThrow.isCanceled(), "a throw during the cooldown window must be rejected");

        // Let the cooldown elapse. getCooldowns() advances on the player's own tick counter, so tick it.
        for (int i = 0; i < ticks + 1; i++) {
            player.getCooldowns().tick();
        }
        helper.assertFalse(player.getCooldowns().isOnCooldown(hook),
                "the cooldown must clear after the configured ticks elapse");

        // Third throw after the window: allowed again, re-charges.
        PlayerInteractEvent.RightClickItem thirdThrow = rightClick(player);
        GrappleCooldownEvents.onRightClickItem(thirdThrow);
        helper.assertFalse(thirdThrow.isCanceled(), "a throw after the cooldown elapses must be allowed again");
        helper.assertTrue(player.getCooldowns().isOnCooldown(hook), "that throw re-charges the cooldown");

        // Before/after cadence table over one cooldown window, mashing a throw every tick.
        int gated = landedThrows(helper, player, hook, ticks, true);
        int stock = landedThrows(helper, player, hook, ticks, false);
        System.out.printf(
                "[grapple-cadence] over %d ticks mashing every tick: stock=%d throws, cooldown(%dt)=%d throws%n",
                ticks, stock, ticks, gated);
        helper.assertTrue(gated <= 2, "with the cooldown, at most ~1 throw lands per window (start + boundary)");
        helper.assertTrue(stock > gated, "without the cooldown, every mashed attempt throws (no gate)");
        helper.succeed();
    }

    /** Reeling in an already-thrown hook must NOT charge the cooldown and must never be blocked. */
    @GameTest(template = "newhavencoregametests.arena")
    public void reelInDoesNotCharge(GameTestHelper helper) {
        ServerPlayer player = fakePlayer(helper, "grapple-reel");
        Item hook = grapplingHook(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(hook));
        player.getCooldowns().removeCooldown(hook);

        // Simulate a hook being out: C&C's PlayerMixin implements IGrapplingState on the player, so
        // giving it a hook makes the next right-click a reel-in, exactly as the item itself branches.
        var stateEntity = new com.github.eterdelta.crittersandcompanions.entity.GrapplingHookEntity(
                com.github.eterdelta.crittersandcompanions.registry.CACEntities.GRAPPLING_HOOK.get(),
                helper.getLevel());
        ((com.github.eterdelta.crittersandcompanions.extension.IGrapplingState) player).setHook(stateEntity);

        PlayerInteractEvent.RightClickItem reelIn = rightClick(player);
        GrappleCooldownEvents.onRightClickItem(reelIn);
        helper.assertFalse(reelIn.isCanceled(), "a reel-in must never be blocked");
        helper.assertFalse(player.getCooldowns().isOnCooldown(hook), "a reel-in must not charge the cooldown");

        // Clean up the transient hook state so it can't leak into another test's player.
        ((com.github.eterdelta.crittersandcompanions.extension.IGrapplingState) player).setHook(null);
        stateEntity.discard();
        helper.succeed();
    }

    /** With the feature flag off, throws are never blocked and never charge — stock behavior. */
    @GameTest(template = "newhavencoregametests.arena")
    public void disabledFlagLetsThrowsThroughUngated(GameTestHelper helper) {
        // Toggle the config to false for the duration of this test, then restore it.
        boolean previous = NewHavenCoreConfig.GRAPPLE_COOLDOWN_ENABLED.get();
        NewHavenCoreConfig.GRAPPLE_COOLDOWN_ENABLED.set(false);
        try {
            ServerPlayer player = fakePlayer(helper, "grapple-off");
            Item hook = grapplingHook(helper);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(hook));
            player.getCooldowns().removeCooldown(hook);

            for (int i = 0; i < 5; i++) {
                PlayerInteractEvent.RightClickItem t = rightClick(player);
                GrappleCooldownEvents.onRightClickItem(t);
                helper.assertFalse(t.isCanceled(), "with the feature off, no throw is ever blocked");
                helper.assertFalse(player.getCooldowns().isOnCooldown(hook),
                        "with the feature off, no throw ever charges a cooldown");
            }
        } finally {
            NewHavenCoreConfig.GRAPPLE_COOLDOWN_ENABLED.set(previous);
        }
        helper.succeed();
    }

    /**
     * Mash a throw every tick over one cooldown window and count how many actually land (are not
     * blocked). With {@code enabled} true this is gated; false is stock. The cooldown is cleared first
     * so both runs start from the same state.
     */
    private static int landedThrows(
            GameTestHelper helper, ServerPlayer player, Item hook, int ticks, boolean enabled) {
        boolean previous = NewHavenCoreConfig.GRAPPLE_COOLDOWN_ENABLED.get();
        NewHavenCoreConfig.GRAPPLE_COOLDOWN_ENABLED.set(enabled);
        player.getCooldowns().removeCooldown(hook);
        int landed = 0;
        try {
            for (int t = 0; t <= ticks; t++) {
                PlayerInteractEvent.RightClickItem attempt = rightClick(player);
                GrappleCooldownEvents.onRightClickItem(attempt);
                if (!attempt.isCanceled()) {
                    landed++;
                }
                player.getCooldowns().tick();
            }
        } finally {
            NewHavenCoreConfig.GRAPPLE_COOLDOWN_ENABLED.set(previous);
            player.getCooldowns().removeCooldown(hook);
        }
        return landed;
    }

    private static PlayerInteractEvent.RightClickItem rightClick(ServerPlayer player) {
        return new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND);
    }

    private static Item grapplingHook(GameTestHelper helper) {
        Item hook = BuiltInRegistries.ITEM.get(GrappleCooldownEvents.GRAPPLING_HOOK_ID);
        helper.assertFalse(hook == net.minecraft.world.item.Items.AIR,
                "the Critters & Companions grappling_hook item must be registered at runtime");
        return hook;
    }

    private static ServerPlayer fakePlayer(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(
                helper.getLevel(), new GameProfile(UUID.randomUUID(), "[nh-" + name + "]"));
    }
}
