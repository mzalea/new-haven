package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Per-thread scratch state shared between the two halves of the Vinery bonemeal-refund fix (see the
 * {@code mixin.suppress} BoneMeal mixins). Bonemeal {@code useOn} runs entirely on the server thread
 * and never re-enters, so a thread-local carries the "was this a real, consuming application?" signal
 * from the point BEFORE Vinery mangles the return value to the point AFTER Vinery has refunded the
 * stack -- the only place the two can be distinguished.
 *
 * <p>The trap this solves: a bonemeal use that hit no valid target (a genuine no-op) and a Vinery
 * full-set refund BOTH leave the hand-stack count unchanged at the end of {@code useOn}, so count alone
 * cannot tell them apart. The pre-Vinery return value can: only a real success returns {@code CONSUME}.
 */
public final class BonemealRefundState {

    private static final ThreadLocal<Boolean> WAS_CONSUME = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Integer> PRE_USE_COUNT = ThreadLocal.withInitial(() -> -1);

    // Vinery's full Winemaker armour set (matched by registry id -- no compile dep on Vinery).
    private static final ResourceLocation STRAW_HAT =
            ResourceLocation.fromNamespaceAndPath("vinery", "straw_hat");
    private static final ResourceLocation WINEMAKER_APRON =
            ResourceLocation.fromNamespaceAndPath("vinery", "winemaker_apron");
    private static final ResourceLocation WINEMAKER_LEGGINGS =
            ResourceLocation.fromNamespaceAndPath("vinery", "winemaker_leggings");
    private static final ResourceLocation WINEMAKER_BOOTS =
            ResourceLocation.fromNamespaceAndPath("vinery", "winemaker_boots");

    private BonemealRefundState() {}

    /**
     * True iff the player is wearing all four Winemaker pieces in the armour slots -- exactly the
     * condition under which Vinery refunds bonemeal. Matched by registry id (helmet=straw_hat,
     * chest=winemaker_apron, legs=winemaker_leggings, boots=winemaker_boots), so this is a no-op when
     * Vinery is absent (those ids never resolve to worn items).
     */
    public static boolean wearingFullWinemakerSet(Player player) {
        return isArmor(player, 3, STRAW_HAT)
                && isArmor(player, 2, WINEMAKER_APRON)
                && isArmor(player, 1, WINEMAKER_LEGGINGS)
                && isArmor(player, 0, WINEMAKER_BOOTS);
    }

    private static boolean isArmor(Player player, int slot, ResourceLocation expectedId) {
        ItemStack stack = player.getInventory().getArmor(slot);
        if (stack.isEmpty()) {
            return false;
        }
        return expectedId.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    /** Record the hand-stack count captured at HEAD (before vanilla may shrink it). */
    public static void setPreUseCount(int count) {
        PRE_USE_COUNT.set(count);
    }

    public static int preUseCount() {
        return PRE_USE_COUNT.get();
    }

    /** Record whether the pre-Vinery return value was a real, consuming success. */
    public static void setWasConsume(boolean wasConsume) {
        WAS_CONSUME.set(wasConsume);
    }

    public static boolean wasConsume() {
        return WAS_CONSUME.get();
    }

    /** Clear both signals at the end of the useOn call so they never leak into a later interaction. */
    public static void clear() {
        WAS_CONSUME.set(Boolean.FALSE);
        PRE_USE_COUNT.set(-1);
    }
}
