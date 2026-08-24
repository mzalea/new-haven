package com.newhaven.core;

/**
 * Pure decision logic for the grappling-hook throw cooldown, split out from the NeoForge event wiring
 * so it can be unit-tested without booting Minecraft (mirrors the {@code Catchup} / {@code CalendarMath}
 * split). Given the config state and the current grapple state, it decides whether a right-click with the
 * Critters &amp; Companions grappling hook should be blocked and whether it should charge a cooldown.
 *
 * <p>The Critters &amp; Companions {@code GrapplingHookItem.use()} handles both actions on the same
 * right-click: if a hook is already out it reels in (pulls the player), otherwise it throws a new hook.
 * We charge a cooldown only on a successful <em>throw</em>; a reel-in never charges (so a throw + its
 * reel-in is one charge, not two). A throw attempted while the item is on cooldown is rejected.
 */
public final class GrappleCooldown {

    private GrappleCooldown() {}

    /** The outcome of a right-click with the grappling hook, decided server-side before the item acts. */
    public static final class Decision {
        /** True when the right-click must be cancelled (the throw is rejected). */
        public final boolean block;
        /** True when a cooldown of the configured length must be charged after the action. */
        public final boolean charge;

        Decision(boolean block, boolean charge) {
            this.block = block;
            this.charge = charge;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Decision other)) {
                return false;
            }
            return block == other.block && charge == other.charge;
        }

        @Override
        public int hashCode() {
            return (block ? 2 : 0) | (charge ? 1 : 0);
        }

        @Override
        public String toString() {
            return "Decision[block=" + block + ", charge=" + charge + "]";
        }
    }

    /** Allow the action, charge nothing (used when the feature is off, or on a reel-in). */
    private static final Decision ALLOW_NO_CHARGE = new Decision(false, false);
    /** Allow the throw and charge the cooldown (a fresh throw while not on cooldown). */
    private static final Decision ALLOW_AND_CHARGE = new Decision(false, true);
    /** Reject the throw (on cooldown), charge nothing. */
    private static final Decision BLOCK = new Decision(true, false);

    /**
     * Decide what to do with a right-click of the grappling hook.
     *
     * @param enabled     the {@code grappling_hook.cooldown_enabled} config flag
     * @param cooldownTicks the configured cooldown length in ticks; a non-positive value disables charging
     * @param hookAlreadyOut true when the player currently has a thrown hook out — this right-click is a
     *                        reel-in, not a throw
     * @param onCooldown  true when the item is currently on the player's cooldown
     * @return the block/charge decision
     */
    public static Decision decide(boolean enabled, int cooldownTicks, boolean hookAlreadyOut, boolean onCooldown) {
        // Feature off, or no meaningful cooldown configured: never block, never charge.
        if (!enabled || cooldownTicks <= 0) {
            return ALLOW_NO_CHARGE;
        }
        // Reeling an already-thrown hook back in is the same right-click but must not charge or be blocked.
        if (hookAlreadyOut) {
            return ALLOW_NO_CHARGE;
        }
        // A fresh throw while the item is still cooling down is rejected server-side.
        if (onCooldown) {
            return BLOCK;
        }
        // A fresh throw off cooldown: let it fly, then charge the cooldown.
        return ALLOW_AND_CHARGE;
    }
}
