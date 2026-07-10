package com.newhaven.hearthfolk.role.farmer;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.economy.EnvironmentSurvey;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.village.Village;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * World-scan implementation of the Farmer's §3.5 environment survey: counts
 * <em>planted</em> farmland blocks — farmland with a crop growing on it —
 * within the village radius, plus live worker and population counts. The
 * result feeds {@link EnvironmentSurvey} which drives
 * {@code CapacityCurve.dailyYield} — poor terrain genuinely produces less,
 * and an empty (tilled-but-unplanted) field yields nothing at all.
 *
 * <p>Planted is the whole gate (captain ruling, notes/hearthfolk-rulings-2026-07-10.md
 * §1): moisture is deliberately not checked — a dry planted field still grows,
 * just slowly, and the ruling's intent is that only unplanted fields are worth
 * zero. Crops are matched by the {@code minecraft:crops} block tag so modded
 * crops that register into it count without integration code.
 *
 * <p>Scan runs synchronously on the server thread. Callers must cache the
 * result via {@link Village#updateSurvey} and only refresh on wake and weekly
 * — never call per-tick.
 */
public final class FarmlandSurvey {

    /** Y half-extent of the scan relative to the village center. */
    static final int SCAN_Y_HALF = 16;

    private FarmlandSurvey() {}

    /**
     * Scan the world around the village and return a fresh {@link EnvironmentSurvey}.
     */
    public static EnvironmentSurvey run(ServerLevel level, Village village) {
        int farmland = countPlantedFarmland(level, village);
        int workers = 0;
        int population = 0;
        AABB leash = new AABB(village.center()).inflate(village.radius());
        List<Villager> villagers = level.getEntitiesOfClass(Villager.class, leash);
        for (Villager v : villagers) {
            population++;
            if (v.getData(HearthfolkAttachments.ROLE_STATE)
                    .isInstalled(RoleInstaller.FARMER, RoleInstaller.FARMER_VERSION)) {
                workers++;
            }
        }
        return new EnvironmentSurvey(farmland, workers, population);
    }

    private static int countPlantedFarmland(ServerLevel level, Village village) {
        BlockPos center = village.center();
        int r = village.radius();
        long rSq = (long) r * r;
        int minX = center.getX() - r;
        int maxX = center.getX() + r;
        int minZ = center.getZ() - r;
        int maxZ = center.getZ() + r;
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - SCAN_Y_HALF);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + SCAN_Y_HALF);

        int count = 0;
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                long dx = x - center.getX();
                long dz = z - center.getZ();
                if (dx * dx + dz * dz > rSq) {
                    continue;
                }
                for (int y = minY; y <= maxY; y++) {
                    mutable.set(x, y, z);
                    var state = level.getBlockState(mutable);
                    if (state.is(Blocks.FARMLAND)
                            && level.getBlockState(mutable.move(0, 1, 0)).is(BlockTags.CROPS)) {
                        count++;
                    }
                }
            }
        }
        return count;
    }
}
