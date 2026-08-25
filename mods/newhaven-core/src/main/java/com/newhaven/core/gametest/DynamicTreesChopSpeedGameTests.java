package com.newhaven.core.gametest;

import com.dtteam.dynamictrees.block.branch.BranchBlock;
import com.dtteam.dynamictrees.config.DTConfigs;
import com.dtteam.dynamictrees.tree.family.Family;
import com.dtteam.dynamictrees.tree.species.Species;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import com.newhaven.core.NewHavenCoreMod;

/**
 * Measurement rig + regression guard for GitHub issue #138 ("trees take forever to chop despite a
 * good axe + enchantments").
 *
 * <p>Root cause: Dynamic Trees derives a branch/trunk block's hardness from its {@code primitive_log}
 * block scaled by the trunk <em>radius</em> (see {@code BasicBranchBlock.getHardness}):
 * <pre>hardness = min(logHardness * treeHardnessMultiplier * radius^2 / 8, maxTreeHardness)</pre>
 * At {@code treeHardnessMultiplier = 1.0} (the value the pack's shipped
 * {@code config-overrides/dynamictrees-server.toml} set) a mature radius-8 trunk resolves to hardness
 * 16.0 — eight times a single vanilla log — so a full trunk breaks like a stack of eight logs even
 * with a good axe. The fix lowers {@code treeHardnessMultiplier} in that server config.
 *
 * <p>This rig never runs a real mining loop. It measures the same fraction Minecraft does — {@code
 * state.getDestroyProgress(player, level, pos)} — and reports ticks-to-break = {@code ceil(1 /
 * progress)} across representative trunk radii and tools. To be a real before/after guard independent
 * of whatever value the config file currently holds, it drives {@code
 * DTConfigs.SERVER.treeHardnessMultiplier} itself: it re-creates the pre-fix pathology at the old
 * value, asserts it is pathological, then applies the shipped fix value and asserts the trunk fells in
 * a reasonable time. The multiplier is restored in a finally block so no other test sees the change.
 */
@GameTestHolder(NewHavenCoreMod.MOD_ID)
public class DynamicTreesChopSpeedGameTests {

    /** Trunk radii to sample: a twig, a mid trunk, and a fully mature radius-8 trunk. */
    private static final int[] RADII = {1, 4, 8};

    /** The value the pack shipped before this fix — the one players are complaining about. */
    private static final double PRE_FIX_MULTIPLIER = 1.0;

    /**
     * The shipped fix value, matching {@code config-overrides/dynamictrees-server.toml}. At this
     * multiplier a radius-8 trunk is hardness {@code 2.0 * 0.25 * 64 / 8 = 4.0} (twice a vanilla log),
     * so a full trunk stays a substantial chop but not an eight-log slog. Measured: r8 = 600 ticks by
     * hand, 100 with a stock iron axe, 19 with Efficiency V (vs 2400 / 400 / 75 before the fix).
     */
    private static final double FIXED_MULTIPLIER = 0.25;

    /**
     * Pre-fix pathology bound: at mult=1.0 a radius-8 trunk by hand measures ~2400 ticks (2 minutes) —
     * eight times a single vanilla log (~300 by hand). We assert it exceeds this to characterize the
     * bug the fix removes.
     */
    private static final int PATHOLOGY_BAREHAND_R8_MIN_TICKS = 1500;

    /**
     * Post-fix ceiling: with the shipped multiplier a fully mature radius-8 trunk, felled by hand, must
     * break within this many ticks — slow but not absurd for the thickest trunk in the game. Measured
     * 600; the 800 bound leaves headroom while still failing the pre-fix ~2400.
     */
    private static final int FIXED_BAREHAND_R8_MAX_TICKS = 800;

    /**
     * Post-fix ceiling with an Efficiency V iron axe: a fully mature trunk must fell within 40 ticks
     * (2 s). A good enchanted axe has to feel good. Measured 19; the 40 bound leaves headroom while
     * still failing the pre-fix 75.
     */
    private static final int FIXED_EFF_AXE_R8_MAX_TICKS = 40;

    /**
     * The core relationship guard, true under any multiplier: an enchanted axe must meaningfully beat
     * bare hands on the thickest trunk (Efficiency + tier must still matter). This stops a future
     * "fix" that flattens hardness to zero and makes tools pointless.
     */
    @GameTest(template = "arena")
    public void efficiencyAndTierStayMeaningful(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));

        double original = DTConfigs.SERVER.treeHardnessMultiplier.get();
        try {
            DTConfigs.SERVER.treeHardnessMultiplier.set(FIXED_MULTIPLIER);
            BlockState trunk = branchState(helper, 8);
            int hand = ticksToBreak(trunk, player, level, pos, ItemStack.EMPTY);
            int ironAxe = ticksToBreak(trunk, player, level, pos, new ItemStack(Items.IRON_AXE));
            int effAxe = ticksToBreak(trunk, player, level, pos, efficiencyAxe(level, 5));

            helper.assertTrue(ironAxe < hand,
                    "a stock iron axe must beat bare hands on a radius-8 trunk (" + ironAxe + " vs " + hand + " ticks)");
            helper.assertTrue(effAxe < ironAxe,
                    "Efficiency V must beat a stock iron axe on a radius-8 trunk (" + effAxe + " vs " + ironAxe + " ticks)");
        } finally {
            DTConfigs.SERVER.treeHardnessMultiplier.set(original);
        }
        helper.succeed();
    }

    /**
     * The before/after regression guard: prints the full radius x tool ticks table at the pre-fix
     * multiplier and again at the shipped fix multiplier, asserts the pre-fix pathology, then asserts
     * the fix keeps a mature trunk within reasonable bounds.
     */
    @GameTest(template = "arena")
    public void matureTrunkFellsInReasonableTime(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));

        // Baseline: a single vanilla log, the mental model a player brings to "chopping a tree".
        BlockState vanillaLog = Blocks.SPRUCE_LOG.defaultBlockState();
        int logHand = ticksToBreak(vanillaLog, player, level, pos, ItemStack.EMPTY);
        int logIron = ticksToBreak(vanillaLog, player, level, pos, new ItemStack(Items.IRON_AXE));
        int logEff = ticksToBreak(vanillaLog, player, level, pos, efficiencyAxe(level, 5));

        double original = DTConfigs.SERVER.treeHardnessMultiplier.get();
        int[] preR8 = new int[2];  // [hand, eff]
        int[] fixR8 = new int[2];
        try {
            DTConfigs.SERVER.treeHardnessMultiplier.set(PRE_FIX_MULTIPLIER);
            preR8 = printTable(helper, "PRE-FIX  (treeHardnessMultiplier=" + PRE_FIX_MULTIPLIER + ")",
                    player, level, pos, vanillaLog, logHand, logIron, logEff);

            DTConfigs.SERVER.treeHardnessMultiplier.set(FIXED_MULTIPLIER);
            fixR8 = printTable(helper, "FIXED    (treeHardnessMultiplier=" + FIXED_MULTIPLIER + ")",
                    player, level, pos, vanillaLog, logHand, logIron, logEff);
        } finally {
            DTConfigs.SERVER.treeHardnessMultiplier.set(original);
        }

        int preHand = preR8[0];
        int fixHand = fixR8[0];
        int fixEff = fixR8[1];

        // Characterize: pre-fix, a mature trunk by hand is absurdly slow (many logs stacked).
        helper.assertTrue(preHand >= PATHOLOGY_BAREHAND_R8_MIN_TICKS,
                "pre-fix radius-8 trunk should be pathological (>= " + PATHOLOGY_BAREHAND_R8_MIN_TICKS
                        + " ticks by hand), measured " + preHand + " - the bug this fix removes");

        // Fixed bound: the shipped multiplier fells a mature trunk in reasonable time.
        helper.assertTrue(fixHand > 0 && fixHand <= FIXED_BAREHAND_R8_MAX_TICKS,
                "post-fix radius-8 trunk by hand must fell within " + FIXED_BAREHAND_R8_MAX_TICKS
                        + " ticks, got " + fixHand);
        helper.assertTrue(fixEff > 0 && fixEff <= FIXED_EFF_AXE_R8_MAX_TICKS,
                "post-fix Efficiency V axe must fell a mature trunk within " + FIXED_EFF_AXE_R8_MAX_TICKS
                        + " ticks, got " + fixEff);
        helper.succeed();
    }

    // --- helpers -----------------------------------------------------------------------------------

    /** Prints the radius x tool table under the current config; returns {radius-8 hand, radius-8 effV}. */
    private static int[] printTable(GameTestHelper helper, String label, Player player, ServerLevel level,
            BlockPos pos, BlockState vanillaLog, int logHand, int logIron, int logEff) {
        StringBuilder table = new StringBuilder();
        table.append("\n[#138] Dynamic Trees chop-speed rig -- ").append(label)
                .append(" (ticks to break; 20 ticks = 1 s)\n");
        table.append(String.format("  %-22s %8s %8s %8s%n", "target", "hand", "ironAxe", "effVAxe"));
        table.append(String.format("  %-22s %8s %8s %8s%n", "vanilla spruce_log",
                str(logHand), str(logIron), str(logEff)));
        int r8Hand = -1;
        int r8Eff = -1;
        for (int radius : RADII) {
            BlockState trunk = branchState(helper, radius);
            int hand = ticksToBreak(trunk, player, level, pos, ItemStack.EMPTY);
            int iron = ticksToBreak(trunk, player, level, pos, new ItemStack(Items.IRON_AXE));
            int eff = ticksToBreak(trunk, player, level, pos, efficiencyAxe(level, 5));
            table.append(String.format("  %-22s %8s %8s %8s%n", "DT trunk radius " + radius,
                    str(hand), str(iron), str(eff)));
            if (radius == 8) {
                r8Hand = hand;
                r8Eff = eff;
            }
        }
        System.out.print(table);
        return new int[] {r8Hand, r8Eff};
    }

    private static String str(int ticks) {
        return ticks == Integer.MAX_VALUE ? "never" : Integer.toString(ticks);
    }

    /**
     * Ticks to break: 1 / per-tick destroy progress, the exact fraction the client accumulates.
     *
     * <p>The state MUST be placed in the world first: Dynamic Trees' hardness reads the radius back from
     * {@code level.getBlockState(pos)} (not the passed state), so an unplaced trunk would resolve to
     * radius 0 (air) and break instantly.
     */
    private static int ticksToBreak(BlockState state, Player player, ServerLevel level, BlockPos pos, ItemStack tool) {
        level.setBlock(pos, state, 3);
        holdTool(player, tool);
        float progress = state.getDestroyProgress(player, level, pos);
        if (progress <= 0.0f) {
            return Integer.MAX_VALUE;
        }
        return (int) Math.ceil(1.0f / progress);
    }

    /**
     * Equip the tool and re-apply its enchantment attribute modifiers to the player. In 1.21.1 an
     * Efficiency axe speeds mining through the {@code MINING_EFFICIENCY} attribute (a held-item
     * attribute effect), which the live game syncs on an equipment change. A mock player never fires
     * that hook, so we apply the modifiers the same way {@code EnchantmentHelper} does — otherwise an
     * enchanted axe would measure identically to a plain one.
     */
    private static void holdTool(Player player, ItemStack tool) {
        AttributeInstance miningEff =
                player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MINING_EFFICIENCY);
        if (miningEff != null) {
            miningEff.removeModifiers();
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        if (miningEff != null && !tool.isEmpty()) {
            EnchantmentHelper.forEachModifier(tool, EquipmentSlot.MAINHAND, (attribute, modifier) -> {
                if (attribute == net.minecraft.world.entity.ai.attributes.Attributes.MINING_EFFICIENCY) {
                    miningEff.addOrUpdateTransientModifier(modifier);
                }
            });
        }
    }

    /**
     * A DT branch/trunk BlockState at the given radius. Prefers the New Haven cypress family (the trees
     * players actually chop); falls back to Dynamic Trees' own built-in oak family, which is registered
     * whenever DT loads. Both use a hardness-2.0 vanilla log as their primitive, so the radius scaling
     * is identical.
     */
    private static BlockState branchState(GameTestHelper helper, int radius) {
        BranchBlock branch = resolveBranch("newhaven:cypress");
        if (branch == null) {
            branch = resolveBranch("dynamictrees:oak");
        }
        helper.assertTrue(branch != null,
                "no Dynamic Trees branch family registered at test time (checked newhaven:cypress, dynamictrees:oak) "
                        + "- cannot measure trunk hardness");
        BlockState state = branch.getStateForRadius(radius);
        helper.assertTrue(branch.getRadius(state) == radius,
                "branch state should carry radius " + radius + ", got " + branch.getRadius(state));
        return state;
    }

    private static BranchBlock resolveBranch(String speciesId) {
        Species species = Species.findSpecies(ResourceLocation.parse(speciesId));
        if (species == null) {
            return null;
        }
        Family family = species.getFamily();
        if (family == null) {
            return null;
        }
        return family.getBranch().orElse(null);
    }

    /** An iron axe carrying Efficiency at the given level, built via the 1.21.1 enchantment registry. */
    private static ItemStack efficiencyAxe(ServerLevel level, int efficiencyLevel) {
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        var registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var efficiency = registry.getOrThrow(Enchantments.EFFICIENCY);
        axe.enchant(efficiency, efficiencyLevel);
        return axe;
    }
}
