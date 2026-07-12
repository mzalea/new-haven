package com.newhaven.sleepatdusk;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The {@code sleepatdusk-common.toml} surface, built with NeoForge's {@link ModConfigSpec}.
 *
 * <p>Chosen over a datapack for the same reason as Tempo: a pack's atmosphere is set once at build
 * time, so reload-without-restart buys nothing and a single tunable file is the vanilla-simple way
 * to ship it. Defaults are vanilla-neutral — {@link #ENABLED} is true but every per-mob flag is
 * {@code false}, so an unconfigured pack behaves exactly like vanilla until a kind is opted in.
 */
public final class SleepConfig {

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.IntValue DUSK_TICK;
    public static final ModConfigSpec.IntValue DAWN_TICK;

    public static final ModConfigSpec.BooleanValue COW;
    public static final ModConfigSpec.BooleanValue PIG;
    public static final ModConfigSpec.BooleanValue SHEEP;
    public static final ModConfigSpec.BooleanValue CHICKEN;
    public static final ModConfigSpec.BooleanValue DEER;
    public static final ModConfigSpec.BooleanValue DUCK;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment(
                "New Haven Sleep at Dusk — passive animals visibly settle at dusk.",
                "Server-side and event-driven. Vanilla-neutral by default: 'enabled' is true but",
                "every per-mob flag is false, so nothing settles until you opt a kind in.");

        ENABLED = b
                .comment("Master switch. When false the mod does nothing at all.")
                .define("enabled", true);

        b.push("window");
        DUSK_TICK = b
                .comment("Day-time tick (0..24000) at which animals begin to settle.",
                        "Vanilla dusk is ~13000 (just after sunset). The settle window is",
                        "[dusk_tick, dawn_tick); it may wrap past midnight if dawn_tick <= dusk_tick.")
                .defineInRange("dusk_tick", 13000, 0, 24000);
        DAWN_TICK = b
                .comment("Day-time tick (0..24000) at which animals wake and resume wandering.",
                        "Vanilla dawn is ~23000..0.")
                .defineInRange("dawn_tick", 23000, 0, 24000);
        b.pop();

        b.push("mobs");
        b.comment("Per-kind opt-in. Hostile mobs are never touched regardless of these flags.");
        COW = b.comment("Settle vanilla cows at dusk.").define("cow", false);
        PIG = b.comment("Settle vanilla pigs at dusk.").define("pig", false);
        SHEEP = b.comment("Settle vanilla sheep at dusk.").define("sheep", false);
        CHICKEN = b.comment("Settle vanilla chickens at dusk.").define("chicken", false);
        DEER = b
                .comment("Settle Naturalist deer at dusk (soft-dep; ignored if Naturalist is absent).")
                .define("deer", false);
        DUCK = b
                .comment("Settle Naturalist ducks at dusk (soft-dep; ignored if Naturalist is absent).")
                .define("duck", false);
        b.pop();

        SPEC = b.build();
    }

    /** Read the live config values into an immutable, Minecraft-free snapshot for a sweep. */
    public static SleepSettings snapshot() {
        return new SleepSettings(
                ENABLED.get(),
                DUSK_TICK.get(),
                DAWN_TICK.get(),
                COW.get(),
                PIG.get(),
                SHEEP.get(),
                CHICKEN.get(),
                DEER.get(),
                DUCK.get());
    }

    private SleepConfig() {}
}
