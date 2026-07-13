package com.newhaven.foodeffects;

import java.util.concurrent.ThreadLocalRandom;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Supplements Aquaculture's fishing drops with an {@code aquaculture:lockbox} based on the
 * hook's biome cell (WaterClass × ClimateBand). Does not replace any existing drops.
 *
 * <p>V1 scope: crate-weight by biome cell only. Seasonal band shift and tackle modifiers are
 * deferred to V2 per SEA_SPEC §11.1 notes 3 and 6.
 */
public final class CatchWrapperHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(CatchWrapperHandler.class);
    @Nullable
    private static final ResourceLocation LOCKBOX_ID = ResourceLocation.tryParse("aquaculture:lockbox");

    private CatchWrapperHandler() {}

    @SubscribeEvent
    public static void onItemFished(ItemFishedEvent event) {
        FishingHook hook = event.getHookEntity();
        // ItemFishedEvent fires server-side in vanilla, but guard defensively.
        if (hook.level().isClientSide()) {
            return;
        }

        String biomeId = resolveBiomeId(hook);
        BiomeCell cell = CatchWrapperConfig.cellForBiome(biomeId);
        double weight  = CatchWrapperConfig.crateWeightForCell(cell);
        double roll    = ThreadLocalRandom.current().nextDouble();
        boolean hit    = roll < weight;

        LOGGER.debug("Catch wrapper: biome={} cell={} weight={} roll={} hit={}",
                biomeId, cell.key(), weight, roll, hit);

        if (hit && LOCKBOX_ID != null) {
            BuiltInRegistries.ITEM.getHolder(LOCKBOX_ID).ifPresent(holder ->
                    event.getDrops().add(new ItemStack(holder.value())));
        }
    }

    @Nullable
    private static String resolveBiomeId(FishingHook hook) {
        return hook.level()
                .getBiome(hook.blockPosition())
                .unwrapKey()
                .map(key -> key.location().toString())
                .orElse(null);
    }
}
