package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
 *
 * <p>Also the shared decision point for the whole layer: {@link #beachpartyActive()} /
 * {@link #crittersActive()} answer "is this mod's suppression switched on right now?" (master switch
 * AND the per-mod switch), and {@link #cancelIf} is the HEAD-cancel each Beachparty ticker/handler
 * mixin runs, so that config-gate is written once instead of copied into every mixin.
 */
public final class BuffSuppressionEvents {

    /** Beachparty's Crocs walk-on-water effect. No legitimate source other than the Crocs curio. */
    private static final ResourceLocation OCEAN_WALK =
            ResourceLocation.fromNamespaceAndPath("beachparty", "ocean_walk");

    private BuffSuppressionEvents() {}

    /** True when the master switch and Beachparty's per-mod switch are both on. */
    public static boolean beachpartyActive() {
        return NewHavenCoreConfig.BUFF_SUPPRESSION_ENABLED.get()
                && NewHavenCoreConfig.SUPPRESS_BEACHPARTY.get();
    }

    /** True when the master switch and the Critters &amp; Companions per-mod switch are both on. */
    public static boolean crittersActive() {
        return NewHavenCoreConfig.BUFF_SUPPRESSION_ENABLED.get()
                && NewHavenCoreConfig.SUPPRESS_CRITTERSANDCOMPANIONS.get();
    }

    /**
     * Cancel the injected callback when {@code active} — the shared body of every Beachparty
     * ticker/event-handler suppressor mixin (they differ only in target and in which predicate
     * feeds {@code active}). A no-op when suppression is off, so the target method runs as stock.
     */
    public static void cancelIf(CallbackInfo ci, boolean active) {
        if (active) {
            ci.cancel();
        }
    }

    @SubscribeEvent
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (!beachpartyActive()) {
            return;
        }
        MobEffect effect = event.getEffectInstance().getEffect().value();
        ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
        if (OCEAN_WALK.equals(id)) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }
}
