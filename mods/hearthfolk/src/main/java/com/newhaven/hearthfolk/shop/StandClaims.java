package com.newhaven.hearthfolk.shop;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.VillagerRoleState;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Block;

/**
 * Ties the three representations of a claim together: the stand's block entity
 * (world truth), the villager's {@link VillagerRoleState} attachment (who to ask
 * on trade), and the {@link VillageRegistry} (survives the villager unloading,
 * enables adoption on death). One entry point so they never drift.
 */
public final class StandClaims {

    private StandClaims() {}

    /**
     * Claim {@code standPos} for {@code villager}. Returns false if there is no
     * stand there or it's already owned by someone else (a claimed stand is
     * never stolen, §3.3).
     */
    public static boolean claim(ServerLevel level, Villager villager, BlockPos standPos, ResourceLocation role) {
        if (!(level.getBlockEntity(standPos) instanceof ShopStandBlockEntity stand)) {
            return false;
        }
        if (!stand.claim(villager.getUUID(), role)) {
            return false;
        }
        VillagerRoleState state = villager.getData(HearthfolkAttachments.ROLE_STATE);
        villager.setData(HearthfolkAttachments.ROLE_STATE, state.withClaim(standPos.immutable()));

        VillageRegistry registry = VillageRegistry.get(level);
        long today = level.getDayTime() / 24000L;
        Village village = registry.getOrCreateAround(standPos, LedgerConfig.DEFAULT, today);
        village.registerClaim(standPos.immutable(), villager.getUUID(), role);
        registry.setDirty();
        return true;
    }

    /**
     * The nearest unclaimed shop stand within {@code radius} of {@code center},
     * or null. Used as the Farmer's one-shot {@code ClaimShopStand} on install
     * (bring-up: the hand-placed spawn stand). Bounded scan — not per-tick.
     */
    @Nullable
    public static BlockPos findUnclaimedStand(ServerLevel level, BlockPos center, int radius) {
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-radius, -4, -radius),
                center.offset(radius, 4, radius))) {
            if (!level.getBlockState(pos).is(HearthfolkBlocks.SHOP_STAND.get())) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof ShopStandBlockEntity stand && !stand.isClaimed()) {
                double distSq = center.distSqr(pos);
                if (distSq < bestDistSq) {
                    bestDistSq = distSq;
                    best = pos.immutable();
                }
            }
        }
        return best;
    }

    /** Convenience for {@link Block} state comparison in other callers. */
    public static boolean isStand(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(HearthfolkBlocks.SHOP_STAND.get());
    }
}
