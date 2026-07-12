package com.newhaven.tempo;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * The three game-bus handlers that carry Tempo's whole behavior. Each is a thin adapter over
 * the pure {@link TempoRates} / {@link TempoTuning} logic:
 *
 * <ul>
 *   <li>{@link #onCropGrow} scales crop growth via {@code CropGrowEvent.Pre}.</li>
 *   <li>{@link #onEntityTick} scales baby aging and breed cooldown, and spawns due babies.</li>
 *   <li>{@link #onBabySpawn} starts a gestation delay in place of the vanilla instant baby.</li>
 * </ul>
 */
public final class TempoEvents {

    private TempoEvents() {}

    /**
     * Scale crop growth. The event fires (server-only) on every random-tick growth attempt but
     * hides vanilla's own roll, so we translate our multiplier into FORCE / DEFAULT / SUPPRESS.
     * Leaving DEFAULT untouched is what lets us <em>compose</em> with Serene Seasons: if the
     * season logic already suppressed this crop, DEFAULT still yields no growth — we never force
     * a crop the season paused unless the pack explicitly configures a &gt;1 multiplier for it.
     */
    @SubscribeEvent
    public static void onCropGrow(CropGrowEvent.Pre event) {
        BlockState state = event.getState();
        double multiplier = TempoTuning.cropMultiplier(state);
        if (multiplier == 1.0) {
            return;
        }
        double roll = event.getLevel().getRandom().nextDouble();
        switch (TempoRates.decideCrop(multiplier, roll)) {
            case FORCE -> event.setResult(CropGrowEvent.Pre.Result.GROW);
            case SUPPRESS -> event.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);
            case DEFAULT -> { /* leave vanilla's own roll in charge */ }
        }
    }

    /**
     * Per-entity tick: first spawn any baby whose gestation is due, then scale the mob's own
     * age progress (baby → adult, or the post-breed cooldown counting down).
     */
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof AgeableMob mob)) {
            return;
        }
        if (!(mob.level() instanceof ServerLevel level)) {
            return;
        }
        deliverIfDue(mob, level);
        scaleAging(mob, level);
    }

    private static void scaleAging(AgeableMob mob, Level level) {
        int age = mob.getAge();
        int dir = age < 0 ? 1 : (age > 0 ? -1 : 0);
        if (dir == 0) {
            return;
        }
        EntityType<?> type = mob.getType();
        double multiplier = dir > 0
                ? TempoTuning.babyGrowthMultiplier(type)
                : TempoTuning.breedCooldownMultiplier(type);
        if (multiplier == 1.0) {
            return;
        }
        int extra = TempoRates.extraAgeDelta(dir, multiplier, level.getRandom().nextDouble());
        if (extra == 0) {
            return;
        }
        int newAge = age + extra;
        // Never let our extra push carry age across the 0 boundary (baby↔adult); vanilla owns
        // that crossing on its own steps.
        newAge = dir > 0 ? Math.min(0, newAge) : Math.max(0, newAge);
        if (newAge != age) {
            mob.setAge(newAge);
        }
    }

    private static void deliverIfDue(AgeableMob mob, ServerLevel level) {
        if (!mob.hasData(TempoAttachments.EXPECTING)) {
            return;
        }
        Expecting expecting = mob.getData(TempoAttachments.EXPECTING);
        if (!expecting.isExpecting() || level.getGameTime() < expecting.dueGameTime()) {
            return;
        }
        mob.removeData(TempoAttachments.EXPECTING);
        var childType = BuiltInRegistries.ENTITY_TYPE.getOptional(expecting.childType());
        if (childType.isEmpty()) {
            return;
        }
        Entity baby = childType.get().create(level);
        if (baby instanceof AgeableMob child) {
            child.setBaby(true);
            child.moveTo(mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), 0.0F);
            level.addFreshEntityWithPassengers(child);
        }
    }

    /**
     * Turn a successful breed into a gestation delay when the mother's species has one
     * configured. We cancel the vanilla instant baby (which makes vanilla start both parents'
     * breed cooldown and reset their love state — so the cooldown still applies exactly once)
     * and record the pending birth on the mother; {@link #deliverIfDue} spawns it when due.
     */
    @SubscribeEvent
    public static void onBabySpawn(BabyEntitySpawnEvent event) {
        if (event.isCanceled()) {
            return;
        }
        Mob parentA = event.getParentA();
        AgeableMob child = event.getChild();
        if (child == null || !(parentA instanceof Animal mother) || !(mother.level() instanceof ServerLevel)) {
            return;
        }
        long ticks = TempoTuning.gestationTicks(mother.getType());
        if (ticks <= 0) {
            return;
        }
        ResourceLocation childType = BuiltInRegistries.ENTITY_TYPE.getKey(child.getType());
        long due = mother.level().getGameTime() + ticks;
        mother.setData(TempoAttachments.EXPECTING, new Expecting(due, childType));
        event.setCanceled(true);
    }
}
