package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

/**
 * Event half of New Haven's buff-suppression layer (the mixin half lives in
 * {@code com.newhaven.core.mixin.suppress}). This handler cancels the one custom effect whose only
 * legitimate source is a suppressed item, so an event is cleaner than a mixin here: Beachparty's
 * Crocs curio applies the custom {@code beachparty:ocean_walk} effect (walk-on-water) on equip, and
 * that effect id has no other source in the pack, so vetoing every application of it fully neutralizes
 * the Crocs buff while the Crocs item stays craftable/wearable/rendered.
 *
 * <p>Matched by effect id string, so newhaven-core carries no compile/runtime dependency on
 * Beachparty -- a no-op when the mod (and thus the effect) is absent.
 */
public final class BuffSuppressionEvents {

    /** Beachparty's Crocs walk-on-water effect. No legitimate source other than the Crocs curio. */
    private static final ResourceLocation OCEAN_WALK =
            ResourceLocation.fromNamespaceAndPath("beachparty", "ocean_walk");

    private BuffSuppressionEvents() {}

    @SubscribeEvent
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (!NewHavenCoreConfig.BUFF_SUPPRESSION_ENABLED.get()) {
            return;
        }
        if (!NewHavenCoreConfig.SUPPRESS_BEACHPARTY.get()) {
            return;
        }
        MobEffect effect = event.getEffectInstance().getEffect().value();
        ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
        if (OCEAN_WALK.equals(id)) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }
}
