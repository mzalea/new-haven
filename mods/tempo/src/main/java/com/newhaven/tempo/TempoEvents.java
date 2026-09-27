package com.newhaven.tempo;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.minecraft.core.BlockPos;

/**
 * The three game-bus handlers that carry Tempo's whole behavior. Each is a thin adapter over
 * the pure {@link TempoRates} / {@link TempoTuning} logic:
 *
 * <ul>
 *   <li>{@link #onCropGrow} scales crop growth via {@code CropGrowEvent.Pre}.</li>
 *   <li>{@link #onTreeGrow} scales sapling→tree growth via {@code BlockGrowFeatureEvent}.</li>
 *   <li>{@link #onEntityTick} scales baby aging, breed cooldown, and chicken egg laying, and spawns
 *       due babies.</li>
 *   <li>{@link #onBabySpawn} starts a gestation delay in place of the vanilla instant baby.</li>
 *   <li>{@link #onMilk} gates repeated milking behind a per-animal cooldown.</li>
 * </ul>
 *
 * <p>Bamboo ({@code BambooStalkBlock}) and the {@code GrowingPlantHeadBlock} family (kelp,
 * twisting/weeping vines) grow through their own {@code randomTick}, which <em>does</em> fire
 * {@code CropGrowEvent.Pre} the same as any crop. {@link #onCropGrow} skips them on purpose: the
 * {@code stalk}-tuned mixins in {@code com.newhaven.tempo.mixin} already cancel the whole
 * {@code randomTick} at the head with probability {@code (1 - stalkMultiplier)}, so applying the
 * crop default on top would gate the same tick twice (see GH #300).
 */
public final class TempoEvents {

    private TempoEvents() {}

    /**
     * Scale crop growth. The event fires (server-only) on every random-tick growth attempt but
     * hides vanilla's own roll, so we translate our multiplier into FORCE / DEFAULT / SUPPRESS.
     * Leaving DEFAULT untouched is what lets us <em>compose</em> with Serene Seasons: if the
     * season logic already suppressed this crop, DEFAULT still yields no growth — we never force
     * a crop the season paused unless the pack explicitly configures a &gt;1 multiplier for it.
     *
     * <p>Bamboo and {@code GrowingPlantHeadBlock}s (kelp, vines) fire this same event, but their
     * own {@code stalk}-tuned mixins already own the full throttle for their {@code randomTick};
     * gating them here too would compound the two rates (GH #300), so they are left untouched.
     */
    @SubscribeEvent
    public static void onCropGrow(CropGrowEvent.Pre event) {
        BlockState state = event.getState();
        if (isStalk(state.getBlock())) {
            return;
        }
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
     * Scale sapling→tree growth. {@code BlockGrowFeatureEvent} fires server-side when a sapling
     * (or fungus/azalea, and modded palm/tropical saplings) has decided, on a random tick, to grow
     * into its configured feature. We can only slow this: cancelling the event with probability
     * {@code (1 - M)} leaves the sapling in place, scaling the effective growth rate to {@code M} ×
     * vanilla. A multiplier &gt;= 1 is left untouched — the event never fires on a tick the sapling
     * chose <em>not</em> to grow, so there is nothing to force.
     */
    @SubscribeEvent
    public static void onTreeGrow(BlockGrowFeatureEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        double multiplier = TempoTuning.treeMultiplier(state);
        if (multiplier >= 1.0) {
            return;
        }
        if (TempoRates.decideCrop(multiplier, event.getRandom().nextDouble()) == TempoRates.Grow.SUPPRESS) {
            event.setCanceled(true);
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
        if (mob instanceof Chicken chicken) {
            slowEggLaying(chicken, level);
        }
    }

    /**
     * Slow the egg timer. Vanilla counts {@code eggTime} down by one each tick in {@code aiStep} and
     * lays at zero; giving back that tick with probability {@code (1 - M)} makes the timer run at
     * {@code M} x vanilla. Same guards as vanilla's countdown, so a chick or a jockey's timer is left
     * alone. Slowdown only: {@code M >= 1} is vanilla.
     */
    private static void slowEggLaying(Chicken chicken, Level level) {
        if (!chicken.isAlive() || chicken.isBaby() || chicken.isChickenJockey()) {
            return;
        }
        double multiplier = TempoTuning.eggLayingMultiplier(chicken.getType());
        if (multiplier >= 1.0) {
            return;
        }
        if (TempoRates.decideCrop(multiplier, level.getRandom().nextDouble()) == TempoRates.Grow.SUPPRESS) {
            chicken.eggTime++;
        }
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

    /**
     * Gate repeated milking behind a per-animal cooldown. Vanilla lets an empty bucket milk a cow,
     * mooshroom, or goat instantly and infinitely; this makes milk regenerate over the in-world day like
     * a sheared sheep's wool. Only a bucket-on-cow/goat click is considered — feeding, breeding,
     * leashing, and a bowl-on-mooshroom for stew pass straight through. The event fires server-side
     * before the entity's own {@code mobInteract} milks, so cancelling it ({@link InteractionResult#FAIL})
     * refuses the milk rather than only hiding it on the client. The animal's last-milked time rides the
     * serialized {@link TempoAttachments#ANIMAL_LAST_MILKED} attachment and is read against the day/night
     * clock, so "per day" holds under the pack's longer days; the decision itself lives in the
     * Minecraft-free {@link MilkCooldown}.
     */
    @SubscribeEvent
    public static void onMilk(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!event.getItemStack().is(Items.BUCKET)) {
            return;
        }
        Entity target = event.getTarget();
        if (!(target instanceof Animal animal) || !isMilkable(animal)) {
            return;
        }

        long cooldown = TempoTuning.milkCooldownTicks(animal.getType());
        long lastMilked = animal.getData(TempoAttachments.ANIMAL_LAST_MILKED);
        long now = animal.level().getDayTime();

        MilkCooldown.Decision decision = MilkCooldown.decide(cooldown, lastMilked, now);
        if (decision.block) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            serverPlayer.displayClientMessage(
                    Component.literal("This one is not ready to be milked yet."), true);
            return;
        }
        if (decision.stamp) {
            animal.setData(TempoAttachments.ANIMAL_LAST_MILKED, now);
        }
    }

    /** Cows (and mooshrooms, which extend {@code Cow}) and goats — the vanilla bucket-milkable animals. */
    private static boolean isMilkable(Animal animal) {
        return animal instanceof Cow || animal instanceof Goat;
    }

    /**
     * Bamboo ({@code BambooStalkBlock}) and the {@code GrowingPlantHeadBlock} family (kelp,
     * twisting/weeping vines) — the blocks whose {@code randomTick} is already fully gated by the
     * {@code stalk}-tuned mixins, so {@link #onCropGrow} must leave them at DEFAULT.
     */
    private static boolean isStalk(Block block) {
        return block instanceof BambooStalkBlock || block instanceof GrowingPlantHeadBlock;
    }
}
