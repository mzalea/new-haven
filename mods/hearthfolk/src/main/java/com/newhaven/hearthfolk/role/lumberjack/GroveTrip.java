package com.newhaven.hearthfolk.role.lumberjack;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * The Lumberjack's {@code GroveTrip} stagecraft (spec §4.3.2): a per-Lumberjack
 * state machine that walks to a mature DT tree carrying an axe, fells exactly one
 * tree by world mutation ({@link DynamicTrees#fell}), immediately replants a
 * sapling at the stump, swaps the axe for a log, and walks the log home. The
 * held-item swap at the fell moment is the point (lane brief §2): anyone who only
 * sees the return leg reads the whole trip — {@code iron_axe} out, a log back.
 *
 * <p>One tree per trip — restraint is the aesthetic (spec §4.3.2, §6 mass-logging
 * is cut). State lives here rather than in the villager's brain (mixin-free, same
 * as the Fisher's {@link com.newhaven.hearthfolk.role.fisher.FisherGoFish}); the
 * {@link LumberjackDriver} owns one instance per live Lumberjack and calls {@link
 * #release} on every non-trip action and on chunk-unload/death, so the held axe
 * or log is always restored to an empty hand — no orphaned equipment.
 *
 * <p>This is the minimum the role needs from the Day Trip chassis (§3.8): travel
 * is vanilla navigation bounded to the leash, not the full breadcrumb/teleport
 * failsafe — that machinery is flagged for a follow-up in STATUS.md (lane brief
 * scope boundary).
 */
public final class GroveTrip {

    private enum Phase { TO_TREE, RETURN, DONE }

    /** Within this squared distance of a target the Lumberjack is "there." */
    private static final double ARRIVE_SQ = 4.0;
    private static final double WALK_SPEED = 0.55;

    private Phase phase = Phase.TO_TREE;
    private BlockPos treeTarget;
    private BlockPos home;
    private boolean felledThisTrip;
    private boolean axeEquipped;
    private ItemStack heldLog = ItemStack.EMPTY;

    /** Begin (or restart) a trip to {@code tree}, returning home to {@code home}. */
    public void begin(BlockPos tree, BlockPos home) {
        this.treeTarget = tree.immutable();
        this.home = home.immutable();
        this.phase = Phase.TO_TREE;
        this.felledThisTrip = false;
    }

    /** Clear all trip state back to idle (called on day-roll) without touching the villager. */
    public void reset() {
        treeTarget = null;
        home = null;
        phase = Phase.TO_TREE;
        felledThisTrip = false;
        heldLog = ItemStack.EMPTY;
        axeEquipped = false;
    }

    /** True once the tree is down, replanted, and the log is home — the trip is spent for the day. */
    public boolean isComplete() {
        return phase == Phase.DONE;
    }

    /** True when no trip is in flight (no target set) — the driver should {@link #begin} one. */
    public boolean isIdle() {
        return treeTarget == null;
    }

    /** True if this trip actually felled a tree (as opposed to aborting on a vanished target). */
    public boolean felled() {
        return felledThisTrip;
    }

    /**
     * Advance the trip. Returns true on the tick the tree is felled (so the driver
     * can mark the registry dirty and count the day's fell). No-op once complete.
     */
    public boolean tick(ServerLevel level, Villager villager) {
        if (treeTarget == null || phase == Phase.DONE) {
            return false;
        }
        return switch (phase) {
            case TO_TREE -> approachAndFell(level, villager);
            case RETURN -> walkHome(villager);
            case DONE -> false;
        };
    }

    private boolean approachAndFell(ServerLevel level, Villager villager) {
        equipAxe(villager);
        // The target vanished (already felled, or grew/updated) — abort cleanly.
        if (!DynamicTrees.isMatureTrunk(level, treeTarget)) {
            phase = Phase.RETURN;
            return false;
        }
        villager.getLookControl().setLookAt(
                treeTarget.getX() + 0.5, treeTarget.getY() + 0.5, treeTarget.getZ() + 0.5);
        Vec3 stand = Vec3.atCenterOf(treeTarget);
        if (villager.distanceToSqr(stand) > ARRIVE_SQ) {
            villager.getNavigation().moveTo(stand.x, stand.y, stand.z, WALK_SPEED);
            return false;
        }
        villager.getNavigation().stop();

        villager.swing(InteractionHand.MAIN_HAND);
        DynamicTrees.Felled result = DynamicTrees.fell(level, treeTarget);
        if (result.isEmpty()) {
            phase = Phase.RETURN;
            return false;
        }
        // Bank the real logs, replant at the stump, and swap the axe for a log —
        // the midpoint narration (lane brief §2).
        villager.getInventory().addItem(new ItemStack(DynamicTrees.logItem(result.species()), result.logs()));
        DynamicTrees.plantSapling(level, treeTarget, result.species());
        level.playSound(null, treeTarget, SoundEvents.WOOD_BREAK, SoundSource.NEUTRAL, 1.0f, 0.9f);
        heldLog = new ItemStack(DynamicTrees.logItem(result.species()));
        villager.setItemSlot(EquipmentSlot.MAINHAND, heldLog.copy());
        villager.setDropChance(EquipmentSlot.MAINHAND, 0f);
        axeEquipped = false;
        felledThisTrip = true;
        phase = Phase.RETURN;
        return true;
    }

    private boolean walkHome(Villager villager) {
        Vec3 dest = Vec3.atBottomCenterOf(home);
        if (villager.distanceToSqr(dest) > ARRIVE_SQ) {
            villager.getNavigation().moveTo(dest.x, dest.y, dest.z, WALK_SPEED);
            return false;
        }
        villager.getNavigation().stop();
        phase = Phase.DONE;
        return false;
    }

    /**
     * Release the trip stance cleanly (spec §4.3.2 clean-interruption): stop
     * navigating and restore the held axe/log to an empty hand. Idempotent — safe
     * on abort, MEET, deposit, chunk-unload, and death. The felled logs stay in
     * personal inventory (they are real items), only the display item is cleared.
     */
    public void release(Villager villager) {
        villager.getNavigation().stop();
        villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        axeEquipped = false;
        heldLog = ItemStack.EMPTY;
    }

    private void equipAxe(Villager villager) {
        if (!axeEquipped && heldLog.isEmpty()) {
            villager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
            villager.setDropChance(EquipmentSlot.MAINHAND, 0f); // never litters the forest on death
            axeEquipped = true;
        }
    }
}
