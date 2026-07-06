package com.newhaven.hearthfolk.role;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.VillagerRoleState;
import com.newhaven.hearthfolk.shop.StandClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Layers Hearthfolk roles onto vanilla villagers at join time (spec §3.2),
 * never replacing {@code Villager#makeBrain}. v1 installs the Farmer: it sets
 * the {@code role_state} attachment flag and runs the one-shot
 * {@code ClaimShopStand} (§4.1.2 #4) — scan for an unclaimed stand nearby and
 * take it. No stand is never an error (Law 4); the villager just retries on a
 * later join.
 *
 * <p>The live WORK behaviors (tend/deposit theater, driven by {@link
 * com.newhaven.hearthfolk.role.farmer.FarmPlan}) attach here in a follow-up pass
 * and land with their own GameTests; this installer establishes the flag and the
 * claim the economy depends on.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class RoleInstaller {

    public static final ResourceLocation FARMER = HearthfolkMod.rl("farmer");
    /** Bump to force a reinstall of the Farmer layer on next join. */
    public static final int FARMER_VERSION = 1;
    private static final int CLAIM_SCAN_RADIUS = 16;

    private RoleInstaller() {}

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof Villager villager
                && event.getLevel() instanceof ServerLevel level) {
            install(level, villager);
        }
    }

    /** Idempotent: safe to call on every join, profession change, or cure. */
    public static void install(ServerLevel level, Villager villager) {
        if (villager.getVillagerData().getProfession() != VillagerProfession.FARMER) {
            return; // professions without a role stay pure vanilla (§3.2)
        }
        VillagerRoleState state = villager.getData(HearthfolkAttachments.ROLE_STATE);
        if (!state.isInstalled(FARMER, FARMER_VERSION)) {
            villager.setData(HearthfolkAttachments.ROLE_STATE, state.withRole(FARMER, FARMER_VERSION));
        }
        tryClaimNearbyStand(level, villager);
    }

    private static void tryClaimNearbyStand(ServerLevel level, Villager villager) {
        if (villager.getData(HearthfolkAttachments.ROLE_STATE).hasClaim()) {
            return;
        }
        BlockPos stand = StandClaims.findUnclaimedStand(level, villager.blockPosition(), CLAIM_SCAN_RADIUS);
        if (stand != null) {
            StandClaims.claim(level, villager, stand, FARMER);
        }
    }
}
