package com.newhaven.core;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.StatFormatter;
import net.minecraft.stats.Stats;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Persistent observations, registered on both physical sides before StatType resolves them. */
public final class OnboardingStats {
    public static final DeferredRegister<ResourceLocation> REGISTRY =
            DeferredRegister.create(Registries.CUSTOM_STAT, NewHavenCoreMod.MOD_ID);
    public static final DeferredHolder<ResourceLocation, ResourceLocation> HELP_VIEWED = register("help_viewed");
    public static final DeferredHolder<ResourceLocation, ResourceLocation> CALENDAR_SEEN = register("calendar_seen");
    public static final DeferredHolder<ResourceLocation, ResourceLocation> WAYPOINT_CREATED = register("waypoint_created");

    private OnboardingStats() {}

    private static DeferredHolder<ResourceLocation, ResourceLocation> register(String path) {
        return REGISTRY.register(path, id -> id);
    }

    public static void initializeFormatters() {
        REGISTRY.getEntries().forEach(stat -> Stats.CUSTOM.get(stat.get(), StatFormatter.DEFAULT));
    }

    /** Boolean observations: duplicate packets/commands do not grow a counter forever. */
    public static void observe(ServerPlayer player, DeferredHolder<ResourceLocation, ResourceLocation> stat) {
        if (player.getStats().getValue(Stats.CUSTOM.get(stat.get())) == 0) {
            player.awardStat(Stats.CUSTOM.get(stat.get()));
        }
    }
}
