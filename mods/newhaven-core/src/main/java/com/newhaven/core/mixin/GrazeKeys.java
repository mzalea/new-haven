package com.newhaven.core.mixin;

/**
 * Shared constant for the sheep-graze mixins. Kept in a plain (non-{@code @Mixin})
 * class because Mixin forbids non-private static fields on mixin classes; as a
 * compile-time constant it inlines at every use site.
 */
final class GrazeKeys {

    /** Persistent key on a sheep: the day-index (level.getDayTime()/24000) it last grazed. */
    static final String GRAZE_DAY_KEY = "newhaven_graze_day";

    private GrazeKeys() {}
}
