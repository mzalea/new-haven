package com.newhaven.hearthfolk.role.lumberjack;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * The one class that knows Dynamic Trees exists (lane brief §4, spec §4.3 "DT
 * integration stance"): everything the Lumberjack does to a DT tree goes through
 * plain block/world operations and registry-id lookups here — <em>no</em>
 * compile-time dependency on the DT API, no mixin, no soft-dep import. DT ships
 * per-species blocks and items under the {@code dynamictrees}/{@code
 * dynamictreesplus} namespaces ({@code oak_sapling} block, {@code oak_branch}
 * trunk/branch block, {@code oak_seed} item); we resolve those by id and mutate
 * the world directly.
 *
 * <p>Verified against dynamictrees-neoforge-1.21.1-1.7.2 (the jar in the pack's
 * mods folder): planting places the {@code <species>_sapling} block, which DT's
 * own random-tick growth then matures into a real tree; felling flood-fills the
 * connected DT branch/leaf blocks from a mature trunk, removes them, and credits
 * a computed log yield to inventory (the yield is our own §8.2-placeholder
 * number, not DT's loot roll — we never touch DT's loot path). Detection reads
 * the branch block's {@code radius} state property by name, so it stays pure
 * even for thick-trunk variants.
 *
 * <p>If DT is absent (unit tests, a stripped pack), every lookup returns empty
 * and every operation is a clean no-op: the Lumberjack degrades to a planter
 * with nothing to plant, then to the generic job-site beat (§4.3.2 fallback).
 */
public final class DynamicTrees {

    /** DT namespaces whose blocks/items we recognise. */
    private static final Set<String> NAMESPACES = Set.of("dynamictrees", "dynamictreesplus");

    /**
     * Local species the Lumberjack plants and fells, in preference order (lane
     * brief §5 "logs/planks of local species"). Oak leads — the pack's temperate
     * baseline; the rest are fallbacks so a village in a birch/spruce biome still
     * has a plantable seed. Kept to broadleaf/conifer timber (no cactus/mushroom
     * DTPlus "trees", which are not log producers).
     */
    static final String[] SPECIES = {"oak", "birch", "spruce", "dark_oak", "acacia", "jungle"};

    /** A branch block this thick (or thicker) counts as a fellable mature trunk (§8.2 placeholder). */
    static final int MATURE_RADIUS = 4;

    /** Never flood-fill past this many blocks — a guard against a pathological megatree. */
    private static final int FELL_SCAN_CAP = 4096;

    private DynamicTrees() {}

    // --- planting ----------------------------------------------------------

    /** The {@code <species>_sapling} block, or {@link Blocks#AIR} if DT/that species is absent. */
    static Block saplingBlock(String species) {
        for (String ns : NAMESPACES) {
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(ns, species + "_sapling"));
            if (block != Blocks.AIR) {
                return block;
            }
        }
        return Blocks.AIR;
    }

    /** The {@code <species>_seed} item (the plantable acorn), or {@link Items#AIR}. */
    static Item seedItem(String species) {
        for (String ns : NAMESPACES) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(ns, species + "_seed"));
            if (item != Items.AIR) {
                return item;
            }
        }
        return Items.AIR;
    }

    /** The vanilla log this species drops when felled (what the Lumberjack sells). */
    static Item logItem(String species) {
        Item log = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(species + "_log"));
        return log == Items.AIR ? Items.OAK_LOG : log;
    }

    /** True if any DT species sapling is registered — i.e. DT is present and can be planted. */
    static boolean available() {
        return !primarySpecies().isEmpty();
    }

    /**
     * The species the Lumberjack plants by default: the first {@link #SPECIES}
     * entry DT actually registers a sapling for, or empty if DT is absent. A
     * biome-aware pick is deferred (spec §6 grove memory); oak-first is the
     * temperate baseline.
     */
    public static String primarySpecies() {
        for (String species : SPECIES) {
            if (saplingBlock(species) != Blocks.AIR) {
                return species;
            }
        }
        return "";
    }

    /**
     * Plant the given species' DT sapling at {@code pos} if the sapling block can
     * survive there (its own {@code canSurvive} vets the soil — no soil guessing
     * on our side). Returns true when a sapling was placed. DT's random-tick
     * growth takes it from there; we never advance growth ourselves.
     */
    static boolean plantSapling(ServerLevel level, BlockPos pos, String species) {
        if (!canPlant(level, pos, species)) {
            return false;
        }
        return level.setBlock(pos, saplingBlock(species).defaultBlockState(), Block.UPDATE_ALL);
    }

    /**
     * True if the species' DT sapling could be placed at {@code pos} right now:
     * DT present, the target replaceable and dry, and the sapling's own {@code
     * canSurvive} accepts the soil below. Read-only — the world survey uses this
     * to gate {@code canPlant} without mutating anything.
     */
    static boolean canPlant(ServerLevel level, BlockPos pos, String species) {
        Block block = saplingBlock(species);
        if (block == Blocks.AIR) {
            return false;
        }
        if (!level.getBlockState(pos).canBeReplaced() || !level.getFluidState(pos).isEmpty()) {
            return false;
        }
        return block.defaultBlockState().canSurvive(level, pos);
    }

    // --- felling -----------------------------------------------------------

    /** True if {@code state} is a DT branch (trunk/limb) block. */
    static boolean isBranch(BlockState state) {
        return matchesDt(state, "_branch");
    }

    /** True if {@code state} is a DT leaf block. */
    static boolean isLeaves(BlockState state) {
        return matchesDt(state, "_leaves");
    }

    /**
     * True if {@code pos} holds a mature, fellable DT trunk: a branch block whose
     * {@code radius} property is at least {@link #MATURE_RADIUS}. A branch with no
     * radius property (unexpected variant) still counts — presence of a DT branch
     * is the honest floor for "there is a tree here."
     */
    static boolean isMatureTrunk(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!isBranch(state)) {
            return false;
        }
        Integer radius = radiusOf(state);
        return radius == null || radius >= MATURE_RADIUS;
    }

    /** The species name parsed from a DT branch/sapling block id ({@code oak_branch} → {@code oak}), or empty. */
    static String speciesOf(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String path = id.getPath();
        int cut = path.lastIndexOf('_');
        return cut > 0 ? path.substring(0, cut) : path;
    }

    /**
     * Fell the mature DT tree rooted at {@code trunkPos} by pure world mutation
     * (spec §4.3.2): flood-fill the connected DT branch and leaf blocks, set them
     * to air, and return a {@link Felled} carrying the species and a computed log
     * yield. No-op (empty yield) if {@code trunkPos} is not a mature trunk. The
     * caller banks the logs and replants — this method only clears the world.
     */
    public static Felled fell(ServerLevel level, BlockPos trunkPos) {
        if (!isMatureTrunk(level, trunkPos)) {
            return Felled.NONE;
        }
        String species = speciesOf(level.getBlockState(trunkPos));

        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
        frontier.add(trunkPos);
        visited.add(trunkPos);
        int branchBlocks = 0;

        while (!frontier.isEmpty() && visited.size() < FELL_SCAN_CAP) {
            BlockPos current = frontier.poll();
            BlockState state = level.getBlockState(current);
            boolean branch = isBranch(state);
            boolean leaves = isLeaves(state);
            if (!branch && !leaves) {
                continue;
            }
            if (branch) {
                branchBlocks++;
            }
            level.removeBlock(current, false);
            for (Direction dir : Direction.values()) {
                addNeighbours(level, current.relative(dir), visited, frontier);
            }
            // Diagonals too — DT branches connect diagonally as they taper.
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = 0; dy <= 1; dy++) {
                        if (dx == 0 && dz == 0) {
                            continue;
                        }
                        addNeighbours(level, current.offset(dx, dy, dz), visited, frontier);
                    }
                }
            }
        }
        return new Felled(species, logYield(branchBlocks));
    }

    private static void addNeighbours(ServerLevel level, BlockPos pos, Set<BlockPos> visited,
                                      ArrayDeque<BlockPos> frontier) {
        if (visited.contains(pos)) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (isBranch(state) || isLeaves(state)) {
            visited.add(pos.immutable());
            frontier.add(pos.immutable());
        }
    }

    /**
     * Logs credited for a felled tree, from its branch-block count. Restraint is
     * the aesthetic (spec §4.3.2 "one tree per trip"): a real tree yields a
     * modest, capped handful, never a lumber flood. §8.2-placeholder tuning.
     */
    static int logYield(int branchBlocks) {
        if (branchBlocks <= 0) {
            return 0;
        }
        return Math.min(6, Math.max(2, branchBlocks / 4));
    }

    private static boolean matchesDt(BlockState state, String suffix) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return NAMESPACES.contains(id.getNamespace()) && id.getPath().endsWith(suffix);
    }

    private static Integer radiusOf(BlockState state) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty("radius");
        if (property instanceof IntegerProperty intProperty) {
            return state.getValue(intProperty);
        }
        return null;
    }

    /** The result of a fell: which species came down and how many logs it yielded. */
    public record Felled(String species, int logs) {
        static final Felled NONE = new Felled("oak", 0);

        public boolean isEmpty() {
            return logs <= 0;
        }
    }
}
