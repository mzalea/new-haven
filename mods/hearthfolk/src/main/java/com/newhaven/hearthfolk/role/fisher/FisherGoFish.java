package com.newhaven.hearthfolk.role.fisher;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * The Fisher's {@code GoFish} stagecraft (spec §4.2.2): a per-Fisher state
 * machine that walks to the {@link FishingSpot}, stands at the water's edge
 * facing the water with a rod in hand, casts, plays the splash/bubble +
 * fishing-ambience loop over the bob point, and on each catch moment rolls the
 * vanilla fish loot into inventory — holding the rolled fish in-hand for a
 * beat first (the "rare catch" reveal, behaviors note §3.2).
 *
 * <p>v1 is particles + sound only. There is <em>no</em> bobber entity and no
 * sitting — the Fisher stands (captain rulings 2026-07-10 §3); a persistent
 * owned {@code VillagerBobberEntity} is a separate follow-up lane, not this one.
 *
 * <p>State lives here rather than in the villager's brain (mixin-free, same as
 * {@link com.newhaven.hearthfolk.role.farmer.TheaterDriver}); the
 * {@link FisherDriver} owns one instance per live Fisher and calls {@link
 * #release} on every non-fishing action and on chunk-unload/death so the held
 * rod is always restored to an empty hand — no orphaned equipment.
 */
public final class FisherGoFish {

    private enum Phase { APPROACH, FISHING, REVEAL }

    /** Within this squared distance of the stand block the Fisher is "at" the spot. */
    private static final double AT_SPOT_SQ = 2.25;
    private static final double WALK_SPEED = 0.5;

    private Phase phase = Phase.APPROACH;
    private int catchTimer;
    private int revealTimer;
    private ItemStack pendingCatch = ItemStack.EMPTY;
    private boolean rodEquipped;

    /** {@code FISHING_SPOT} memory (§4.2.2), revalidated daily by the driver. */
    private FishingSpot spot;
    private long spotDay = Long.MIN_VALUE;

    // --- spot memory --------------------------------------------------------

    /** True when a valid spot is known for {@code day} (daily revalidation). */
    public boolean hasSpot(long day) {
        return spot != null && spotDay == day;
    }

    public FishingSpot spot() {
        return spot;
    }

    /** Record the result of a {@link LocateFishingSpot#find} for {@code day}. */
    public void rememberSpot(Optional<FishingSpot> found, long day) {
        this.spot = found.orElse(null);
        this.spotDay = day;
        if (this.spot == null) {
            phase = Phase.APPROACH; // no water: nothing to fish, degrade cleanly
        }
    }

    // --- the beat -----------------------------------------------------------

    /**
     * Advance the stagecraft by {@code elapsedTicks} of world time. Returns true
     * on the tick a catch actually banks into inventory (so the driver can mark
     * the registry dirty). No-op with no spot.
     */
    public boolean tick(ServerLevel level, Villager villager, boolean raining, int elapsedTicks) {
        if (spot == null) {
            return false;
        }
        equipRod(villager);
        // Face the water and HOLD it: write the bob point into LOOK_TARGET every
        // tick so the CORE LookAtTargetSink drives his head at the water and the
        // day-package's social look-at-villager filler can never steal his gaze
        // (that flicker toward a nearby villager is the "distracted Fisher" bug).
        Vec3 bobCenter = new Vec3(spot.bob().getX() + 0.5, spot.bob().getY(), spot.bob().getZ() + 0.5);
        villager.getLookControl().setLookAt(bobCenter.x, bobCenter.y, bobCenter.z);
        villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(bobCenter));

        Vec3 standCenter = Vec3.atBottomCenterOf(spot.stand().above());
        if (villager.distanceToSqr(standCenter) > AT_SPOT_SQ) {
            villager.getNavigation().moveTo(standCenter.x, standCenter.y, standCenter.z, WALK_SPEED);
            phase = Phase.APPROACH;
            return false;
        }
        villager.getNavigation().stop();

        switch (phase) {
            case APPROACH -> startCast(level, villager, raining);
            case FISHING -> {
                emitAmbience(level);
                catchTimer -= elapsedTicks;
                if (catchTimer <= 0) {
                    triggerCatch(level, villager);
                }
            }
            case REVEAL -> {
                revealTimer -= elapsedTicks;
                if (revealTimer <= 0) {
                    return bankCatch(villager, raining);
                }
            }
        }
        return false;
    }

    /**
     * Release the fishing stance cleanly (spec §4.2.2 clean-interruption): stop
     * navigating, bank any mid-reveal catch so it is never lost, and restore the
     * held rod to an empty hand. Idempotent — safe on abort, MEET, deposit,
     * chunk-unload, and death.
     */
    public void release(Villager villager) {
        villager.getNavigation().stop();
        villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
        if (!pendingCatch.isEmpty()) {
            villager.getInventory().addItem(pendingCatch);
            pendingCatch = ItemStack.EMPTY;
        }
        villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        rodEquipped = false;
        phase = Phase.APPROACH;
    }

    // --- phases -------------------------------------------------------------

    private void startCast(ServerLevel level, Villager villager, boolean raining) {
        villager.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        playAt(level, spot.bob(), SoundEvents.FISHING_BOBBER_THROW, 0.4f, 0.9f);
        phase = Phase.FISHING;
        catchTimer = FishTuning.catchIntervalTicks(raining);
    }

    private void triggerCatch(ServerLevel level, Villager villager) {
        // The Fisher keeps only what his stock table can sell (FishWork.sellable);
        // anything else — vanilla's 13% pufferfish roll, notably — is thrown back
        // and rolled again, else it would sit in his inventory forever (deposit
        // moves only sellable ids). Bounded retries keep the catch effectively
        // deterministic for the GameTest chain.
        ItemStack fish = ItemStack.EMPTY;
        for (int roll = 0; roll < 8 && fish.isEmpty(); roll++) {
            fish = rollFishLoot(level, bobCenter()).stream()
                    .filter(s -> !s.isEmpty() && FishWork.sellable(s))
                    .findFirst().orElse(ItemStack.EMPTY);
        }
        if (fish.isEmpty()) {
            catchTimer = FishTuning.BASE_CATCH_INTERVAL; // nothing keepable: try again later
            return;
        }
        villager.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH,
                bobCenter().x, bobCenter().y, bobCenter().z, 16, 0.3, 0.1, 0.3, 0.1);
        playAt(level, spot.bob(), SoundEvents.FISHING_BOBBER_SPLASH, 0.6f, 1.0f);
        pendingCatch = fish;
        villager.setItemSlot(EquipmentSlot.MAINHAND, fish.copy()); // the reveal: fish in hand
        phase = Phase.REVEAL;
        revealTimer = FishTuning.CATCH_REVEAL_TICKS;
    }

    private boolean bankCatch(Villager villager, boolean raining) {
        villager.getInventory().addItem(pendingCatch);
        pendingCatch = ItemStack.EMPTY;
        villager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.FISHING_ROD));
        phase = Phase.FISHING;
        catchTimer = FishTuning.catchIntervalTicks(raining);
        return true;
    }

    // --- helpers ------------------------------------------------------------

    private void equipRod(Villager villager) {
        if (!rodEquipped) {
            villager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.FISHING_ROD));
            villager.setDropChance(EquipmentSlot.MAINHAND, 0f); // never litters the shore on death
            rodEquipped = true;
        }
    }

    private void emitAmbience(ServerLevel level) {
        Vec3 b = bobCenter();
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH,
                b.x, b.y, b.z, 2, 0.2, 0.05, 0.2, 0.0);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE,
                b.x, b.y, b.z, 3, 0.2, 0.0, 0.2, 0.0);
    }

    private Vec3 bobCenter() {
        return new Vec3(spot.bob().getX() + 0.5, spot.bob().getY() + 0.9, spot.bob().getZ() + 0.5);
    }

    private static void playAt(ServerLevel level, BlockPos pos, net.minecraft.sounds.SoundEvent sound,
                               float volume, float pitch) {
        level.playSound(null, pos, sound, SoundSource.NEUTRAL, volume, pitch);
    }

    /** Test/debug hook: fast-forward to the next catch moment. */
    public void forceCatchNow() {
        phase = Phase.FISHING;
        catchTimer = 0;
    }

    /**
     * Roll the vanilla fish loot table at {@code origin} with a rod as the tool
     * — the Fisher's catch source. Static and side-effect-free so GameTests can
     * assert the roll without driving the whole state machine.
     */
    public static List<ItemStack> rollFishLoot(ServerLevel level, Vec3 origin) {
        LootTable table = level.getServer().reloadableRegistries()
                .getLootTable(BuiltInLootTables.FISHING_FISH);
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.FISHING_ROD))
                .withLuck(0f)
                .create(LootContextParamSets.FISHING);
        return table.getRandomItems(params);
    }
}
