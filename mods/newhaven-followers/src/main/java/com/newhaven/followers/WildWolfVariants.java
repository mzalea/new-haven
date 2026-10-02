package com.newhaven.followers;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.WolfVariant;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Wild wolves ignore the vanilla biome-to-coat mapping: each one rolls a coat
 * uniformly at random across every registered wolf variant the first time it
 * enters the world, so all nine skins turn up everywhere, equally rare. The roll
 * is recorded with a one-shot flag in the wolf's persistent data so it never
 * re-rolls on chunk reload. Tamed wolves and bred pups keep the coat they have.
 *
 * <p>Runs on {@link EntityJoinLevelEvent} rather than {@code FinalizeSpawnEvent}
 * because vanilla assigns the biome coat <em>inside</em> {@code finalizeSpawn},
 * after that event — joining the level is the first point our roll survives.
 */
@EventBusSubscriber(modid = NewHavenFollowersMod.MOD_ID)
public final class WildWolfVariants {

    private static final String ROLLED = "newhaven_followers_wild_coat";

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()
                || !(event.getEntity() instanceof Wolf wolf)
                || wolf.isTame() || wolf.isBaby()
                || wolf.getPersistentData().getBoolean(ROLLED)) {
            return;
        }
        List<Holder.Reference<WolfVariant>> variants = event.getLevel().registryAccess()
                .registryOrThrow(Registries.WOLF_VARIANT).holders().toList();
        if (!variants.isEmpty()) {
            wolf.setVariant(variants.get(wolf.getRandom().nextInt(variants.size())));
        }
        wolf.getPersistentData().putBoolean(ROLLED, true);
    }

    private WildWolfVariants() {}
}
