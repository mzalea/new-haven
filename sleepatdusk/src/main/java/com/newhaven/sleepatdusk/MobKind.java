package com.newhaven.sleepatdusk;

/**
 * The passive-animal kinds this mod can settle. Vanilla livestock plus the two Naturalist
 * soft-dep targets. Deliberately a closed set: hostile mobs are never a kind here, so they can
 * never be settled regardless of config (see {@link SleepMobs}).
 */
public enum MobKind {
    COW,
    PIG,
    SHEEP,
    CHICKEN,
    /** Naturalist deer (soft-dep, resolved by class name). */
    DEER,
    /** Naturalist duck (soft-dep, resolved by class name). */
    DUCK
}
