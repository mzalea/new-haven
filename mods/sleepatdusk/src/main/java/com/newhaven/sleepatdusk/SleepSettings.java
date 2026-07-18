package com.newhaven.sleepatdusk;

/**
 * An immutable snapshot of the resolved {@code sleepatdusk-common.toml} surface — no Minecraft
 * types, so the gating and window logic unit-test without a game. {@link SleepConfig#snapshot()}
 * reads the live {@link net.neoforged.neoforge.common.ModConfigSpec} into one of these each sweep.
 *
 * <p>Vanilla-neutral by construction: {@link #VANILLA} has every per-kind flag {@code false}, so
 * an un-tuned pack settles nothing even with {@link #enabled} true. A pack opts kinds in one at a
 * time.
 */
public record SleepSettings(
        boolean enabled,
        int duskTick,
        int dawnTick,
        boolean cow,
        boolean pig,
        boolean sheep,
        boolean chicken,
        boolean deer,
        boolean duck) {

    /** The default, do-nothing config: enabled but every kind off. */
    public static final SleepSettings VANILLA =
            new SleepSettings(true, 13000, 23000, false, false, false, false, false, false);

    /** Is the settle behavior live at this raw {@code level.getDayTime()}? */
    public boolean isSettleTime(long dayTime) {
        return enabled && SleepWindow.isSettleTime(SleepWindow.timeOfDay(dayTime), duskTick, dawnTick);
    }

    /** Should this kind settle under the current config? {@code false} for any disabled kind. */
    public boolean settles(MobKind kind) {
        return switch (kind) {
            case COW -> cow;
            case PIG -> pig;
            case SHEEP -> sheep;
            case CHICKEN -> chicken;
            case DEER -> deer;
            case DUCK -> duck;
        };
    }

    /** True if at least one kind is enabled — lets the driver skip the entity sweep entirely. */
    public boolean anyEnabled() {
        return cow || pig || sheep || chicken || deer || duck;
    }
}
