package com.newhaven.core;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registers the five "well fed" marker status effects — one per AppleSeed nutrient group — that give
 * the reward a persistent, glanceable icon in the effect tray while a group is nourished. They carry NO
 * attribute modifiers: the real bonuses stay in AppleSeed's config (see appleseed-common.toml), and
 * these are purely a legible marker. {@link DietStatusSync} adds and removes them to track each group's
 * fill; this class is the registry plus the apply/clear helpers.
 *
 * <p>Registration is vanilla-only (no AppleSeed types), so it is safe to load on any server. The effect
 * ids drive both the icon texture ({@code assets/newhaven_core/textures/mob_effect/<path>.png}) and the
 * localized name ({@code effect.newhaven_core.<path>}); newhaven-core ships to clients, so both travel
 * with the jar.
 */
public final class DietStatusEffects {

    /** A marker effect: no ticking behaviour, no modifiers — just a coloured name and an icon. */
    private static final class MarkerMobEffect extends MobEffect {
        private MarkerMobEffect(MobEffectCategory category, int color) {
            super(category, color);
        }
    }

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, NewHavenCoreMod.MOD_ID);

    // AppleSeed group id -> effect registry path (also the texture file name and lang-key suffix). Cozy
    // table words match the pack's readout voice: vegetables=greens, proteins=meat, sugars=sweets.
    private static final Map<String, String> PATHS = Map.of(
            "grains", "well_fed_grains",
            "fruits", "well_fed_fruit",
            "vegetables", "well_fed_greens",
            "proteins", "well_fed_meat",
            "sugars", "well_fed_sweets");

    private static final Map<String, Holder<MobEffect>> BY_GROUP = new HashMap<>();

    static {
        for (String group : DietPerks.GROUPS) {
            int color = DietPerks.color(group);
            BY_GROUP.put(group, EFFECTS.register(PATHS.get(group),
                    () -> new MarkerMobEffect(MobEffectCategory.BENEFICIAL, color)));
        }
    }

    private DietStatusEffects() {}

    /** Show the group's marker on a player if it is not already showing (an infinite, particle-free icon). */
    static void apply(ServerPlayer player, String group) {
        Holder<MobEffect> effect = BY_GROUP.get(group);
        if (effect != null && !player.hasEffect(effect)) {
            // duration INFINITE, amplifier 0, ambient, particles OFF, icon ON.
            player.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, 0,
                    true, false, true));
        }
    }

    /** Remove the group's marker from a player if it is showing. */
    static void clear(ServerPlayer player, String group) {
        Holder<MobEffect> effect = BY_GROUP.get(group);
        if (effect != null && player.hasEffect(effect)) {
            player.removeEffect(effect);
        }
    }
}
