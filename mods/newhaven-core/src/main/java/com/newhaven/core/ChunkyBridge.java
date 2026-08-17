package com.newhaven.core;

import java.lang.reflect.Method;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.ModList;

/**
 * Soft, reflection-based bridge to Chunky's public API
 * ({@code org.popcraft.chunky.api.ChunkyAPI}, reached via {@code ChunkyProvider.get().getApi()}).
 *
 * <p>Reflection keeps Chunky a runtime-<em>optional</em> dependency: no compile coupling, and every
 * call fails safe to "no pregen" if Chunky is absent or the API shape ever changes. The world key is
 * the dimension id string (e.g. {@code minecraft:overworld}) — exactly the key Chunky stores its
 * per-world tasks under. {@code isRunning} is true only while a task is actively generating: Chunky
 * removes a task from its live map when paused (and {@code continueTask} reloads it), so a paused
 * task reads as not-running here, which is what {@link Hibernation} wants.
 */
public final class ChunkyBridge {

    private static Boolean present;                 // lazily resolved: is the chunky mod loaded?
    private static Object api;                       // cached ChunkyAPI instance
    private static Method mIsRunning;
    private static Method mPause;
    private static Method mContinue;
    private static boolean initFailed;

    private ChunkyBridge() {}

    /** True when the Chunky mod is present. Cheap after the first call. */
    public static boolean isLoaded() {
        if (present == null) {
            present = ModList.get().isLoaded("chunky");
        }
        return present;
    }

    private static boolean init() {
        if (api != null) {
            return true;
        }
        if (initFailed || !isLoaded()) {
            return false;
        }
        try {
            Object chunky = Class.forName("org.popcraft.chunky.ChunkyProvider").getMethod("get").invoke(null);
            Object a = chunky.getClass().getMethod("getApi").invoke(chunky);
            Class<?> apiCls = a.getClass();
            mIsRunning = apiCls.getMethod("isRunning", String.class);
            mPause = apiCls.getMethod("pauseTask", String.class);
            mContinue = apiCls.getMethod("continueTask", String.class);
            api = a;
            return true;
        } catch (Throwable t) {
            initFailed = true;   // never retry a broken reflection path
            return false;
        }
    }

    private static String worldKey(ServerLevel level) {
        return level.dimension().location().toString();
    }

    /** True when Chunky is actively generating this level (paused tasks read false). */
    public static boolean isRunning(ServerLevel level) {
        if (!init()) {
            return false;
        }
        try {
            return (Boolean) mIsRunning.invoke(api, worldKey(level));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Pause this level's pregeneration task; false if none or Chunky absent. */
    public static boolean pause(ServerLevel level) {
        if (!init()) {
            return false;
        }
        try {
            return (Boolean) mPause.invoke(api, worldKey(level));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Resume this level's paused pregeneration task; false if none or Chunky absent. */
    public static boolean resume(ServerLevel level) {
        if (!init()) {
            return false;
        }
        try {
            return (Boolean) mContinue.invoke(api, worldKey(level));
        } catch (Throwable t) {
            return false;
        }
    }
}
