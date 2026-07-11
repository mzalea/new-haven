package com.newhaven.hearthfolk.role.lumberjack;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * The Lumberjack's {@code PlantSaplingRounds} beat (spec §4.3.2): walk the
 * village perimeter and plant real DT saplings on open ground, spaced apart, up
 * to a daily cap. This alone — with no fell trip at all — is a shippable
 * Lumberjack v0, and it is the environment-contract recovery path (lane brief
 * §1): a village with no mature tree still gets a Lumberjack who plants its
 * future forest.
 *
 * <p>A per-Lumberjack state machine that walks to each surveyed plant spot
 * ({@link LocateGrove#plantSpots}) holding a seed acorn, places the species'
 * sapling by pure world mutation, and moves to the next. State lives here
 * (mixin-free, same as {@link GroveTrip}); the {@link LumberjackDriver} calls
 * {@link #release} on every non-planting action and on chunk-unload/death so the
 * held seed never orphans.
 */
public final class PlantSaplingRounds {

    private static final double ARRIVE_SQ = 4.0;
    private static final double WALK_SPEED = 0.5;

    private final Deque<BlockPos> queue = new ArrayDeque<>();
    private String species = "";
    private int plantedThisRound;
    private boolean seedEquipped;

    /** Begin a round over {@code spots}, planting {@code species}. */
    public void begin(List<BlockPos> spots, String species) {
        queue.clear();
        queue.addAll(spots);
        this.species = species;
        this.plantedThisRound = 0;
    }

    /** True once every queued spot has been visited — the round is spent. */
    public boolean isComplete() {
        return queue.isEmpty();
    }

    /** Saplings actually placed this round (some spots may have become invalid). */
    public int planted() {
        return plantedThisRound;
    }

    /**
     * Advance the round. Returns true on the tick a sapling is actually placed.
     * No-op once the queue is empty or DT is absent.
     */
    public boolean tick(ServerLevel level, Villager villager) {
        if (queue.isEmpty() || species.isEmpty()) {
            return false;
        }
        equipSeed(villager);
        BlockPos spot = queue.peekFirst();
        villager.getLookControl().setLookAt(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
        Vec3 dest = Vec3.atBottomCenterOf(spot);
        if (villager.distanceToSqr(dest) > ARRIVE_SQ) {
            villager.getNavigation().moveTo(dest.x, dest.y, dest.z, WALK_SPEED);
            return false;
        }
        villager.getNavigation().stop();
        queue.pollFirst();
        villager.swing(InteractionHand.MAIN_HAND);
        if (DynamicTrees.plantSapling(level, spot, species)) {
            plantedThisRound++;
            level.playSound(null, spot, SoundEvents.GRASS_PLACE, SoundSource.NEUTRAL, 0.6f, 1.0f);
            return true;
        }
        return false;
    }

    /** Restore the held seed to an empty hand. Idempotent — safe on any interruption. */
    public void release(Villager villager) {
        villager.getNavigation().stop();
        villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        seedEquipped = false;
    }

    private void equipSeed(Villager villager) {
        if (seedEquipped) {
            return;
        }
        Item seed = DynamicTrees.seedItem(species);
        if (seed != Items.AIR) {
            villager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(seed));
            villager.setDropChance(EquipmentSlot.MAINHAND, 0f);
        }
        seedEquipped = true;
    }
}
