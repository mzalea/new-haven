package com.newhaven.sleepatdusk;

import net.minecraft.world.entity.Entity;

/**
 * Naturalist soft-dependency, resolved by class name so this mod compiles and loads with no
 * Naturalist jar on the path (no {@code compileOnly} coordinate, matching the reflection soft-dep
 * pattern the pack already uses for Serene Seasons in {@code foodeffects}).
 *
 * <p>Each target (deer, duck) is looked up once against a small list of candidate fully-qualified
 * class names and cached. The brief names {@code naturalist.common.entity.*}; Starfish Studios'
 * Naturalist actually ships under {@code com.starfish_studios.naturalist.common.entity.*}, so both
 * are tried and whichever resolves wins. A {@code ClassNotFoundException} on every candidate leaves
 * the target unresolved — {@link #isDeer}/{@link #isDuck} then always return {@code false}, so the
 * mod is a no-op for those kinds when Naturalist is absent.
 */
public final class NaturalistSoftDep {

    private static final String[] DEER_CANDIDATES = {
        "com.starfish_studios.naturalist.common.entity.Deer",
        "naturalist.common.entity.Deer",
    };
    private static final String[] DUCK_CANDIDATES = {
        "com.starfish_studios.naturalist.common.entity.Duck",
        "naturalist.common.entity.Duck",
    };

    private static final Class<?> DEER_CLASS = resolve(DEER_CANDIDATES);
    private static final Class<?> DUCK_CLASS = resolve(DUCK_CANDIDATES);

    private NaturalistSoftDep() {}

    /** Whether the Naturalist deer class resolved on this classpath. */
    public static boolean present() {
        return DEER_CLASS != null || DUCK_CLASS != null;
    }

    public static boolean isDeer(Entity entity) {
        return DEER_CLASS != null && DEER_CLASS.isInstance(entity);
    }

    public static boolean isDuck(Entity entity) {
        return DUCK_CLASS != null && DUCK_CLASS.isInstance(entity);
    }

    private static Class<?> resolve(String[] candidates) {
        for (String name : candidates) {
            try {
                return Class.forName(name, false, NaturalistSoftDep.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError ignored) {
                // Try the next candidate; absence is expected when Naturalist is not installed.
            }
        }
        return null;
    }
}
