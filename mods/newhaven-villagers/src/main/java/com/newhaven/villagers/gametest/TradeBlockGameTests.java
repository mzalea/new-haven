package com.newhaven.villagers.gametest;

import com.newhaven.villagers.NewhavenVillagersMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * Headless proof that {@link com.newhaven.villagers.VillagerTradeBlock} does its
 * one job — cancel the interact that would open the vanilla merchant screen —
 * and only for villagers. Gated by {@code neoforge.enabledGameTestNamespaces}
 * in build.gradle, so it runs under {@code runGameTestServer} (and CI), never in
 * a shipped server. Uses the shared flat {@code newhaven_villagers:arena}.
 *
 * <p>The block rides {@code PlayerInteractEvent.EntityInteract}, so we post a
 * real event onto the game bus and assert the handler's effect directly —
 * cheaper and less brittle than driving a full {@code Player#interactOn}.
 */
@GameTestHolder(NewhavenVillagersMod.MOD_ID)
public class TradeBlockGameTests {

    /** Right-clicking a villager is swallowed with SUCCESS — no trade screen. */
    @GameTest(template = "arena")
    public void villagerInteractIsBlocked(GameTestHelper helper) {
        Villager villager = helper.spawn(EntityType.VILLAGER, 4, 1, 4);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        var event = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, villager);
        NeoForge.EVENT_BUS.post(event);

        helper.assertTrue(event.isCanceled(), "villager interact was not canceled");
        helper.assertTrue(event.getCancellationResult() == InteractionResult.SUCCESS,
                "villager interact cancellation result was not SUCCESS");
        helper.succeed();
    }

    /** A non-villager (cow) is untouched — the block is villager-scoped. */
    @GameTest(template = "arena")
    public void nonVillagerInteractPassesThrough(GameTestHelper helper) {
        Cow cow = helper.spawn(EntityType.COW, 4, 1, 4);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        var event = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, cow);
        NeoForge.EVENT_BUS.post(event);

        helper.assertFalse(event.isCanceled(), "non-villager interact should not be canceled");
        helper.succeed();
    }
}
