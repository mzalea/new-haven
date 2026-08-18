package com.newhaven.core;

import static com.newhaven.core.TreeArtifactCleanupCore.BRANCH;
import static com.newhaven.core.TreeArtifactCleanupCore.GROUND;
import static com.newhaven.core.TreeArtifactCleanupCore.K_LOG;
import static com.newhaven.core.TreeArtifactCleanupCore.LEAF;
import static com.newhaven.core.TreeArtifactCleanupCore.UNKNOWN;
import static com.newhaven.core.TreeArtifactCleanupCore.pack;
import static com.newhaven.core.TreeArtifactCleanupCore.ux;
import static com.newhaven.core.TreeArtifactCleanupCore.uy;
import static com.newhaven.core.TreeArtifactCleanupCore.uz;

import com.dtteam.dynamictrees.block.leaves.DynamicLeavesBlock;
import com.dtteam.dynamictrees.tree.TreeHelper;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.slf4j.Logger;

/**
 * Lazy cleanup of floating tree debris left by worldgen. A pre-generated world grows Dynamic Trees
 * whose crowns don't always connect back to the trunk — chiefly baobab, which strands short branch
 * fragments in the air (the bare "sticks in the sky" a player reported) — plus the occasional leaf
 * cluster detached from any tree. On a chunk's first real visit this removes exactly those, then never
 * looks again.
 *
 * <p><b>What is removed, precisely</b> (the judgment lives in {@link TreeArtifactCleanupCore}):
 * <ul>
 *   <li>A <b>branch</b> block only when the connected {@code {branch + log}} component it belongs to is
 *       <em>not grounded</em> — contains no log and no block resting on solid ground. A branch that
 *       connects down to its trunk/soil is kept; one that floats free is the artifact.</li>
 *   <li>A <b>leaf</b> block only when its connected leaf cluster is <em>neither</em> grounded (so
 *       Still&nbsp;Life bushes, leaf-only but sitting on the ground, are safe) <em>nor</em> within
 *       {@code support_radius} of a log or a grounded branch (so real canopies and their gappy fringes
 *       are safe — this mirrors vanilla's own leaf-decay reach).</li>
 * </ul>
 *
 * <p><b>What can never be touched:</b> only leaf and branch blocks are ever candidates — terrain,
 * logs, structures, and player-placed blocks are never in the working set, so they cannot be deleted.
 * Any component that reaches an <em>unloaded</em> neighbour chunk is treated as possibly-connected and
 * kept, so a tree straddling a chunk border is never half-deleted; those border fragments are swept
 * from whichever side sees them fully. Reads neighbour chunks only if already loaded (never force-loads).
 *
 * <p>Gated exactly like {@link WildlifeRepopulation}: a serialized {@code CHUNK_TREE_CLEANUP_VERSION}
 * sweeps a chunk once when its stored version is behind the config (bump to re-sweep), and only a real
 * player visit (someone online and within view distance) consumes it, so a Chunky pregen never triggers
 * the pass. Overworld only; server-side; config-gated; all Dynamic Trees API is reached only behind the
 * {@link #dtPresent()} gate, so the handler is class-load-safe when DT is absent.
 */
public final class TreeArtifactCleanup {

    private static final Logger LOG = LogUtils.getLogger();

    // Block-edit flags: tell clients, skip neighbour-shape recalculation and neighbour updates, and
    // suppress drops — a quiet removal that cannot cascade into further block updates.
    private static final int EDIT_FLAGS =
            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private static Boolean dtLoaded;

    private TreeArtifactCleanup() {}

    private static boolean dtPresent() {
        if (dtLoaded == null) {
            dtLoaded = ModList.get().isLoaded("dynamictrees");
        }
        return dtLoaded;
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        // No Dynamic Trees type is referenced before this gate.
        if (!NewHavenCoreConfig.TREE_CLEANUP_ENABLED.get() || !dtPresent()) {
            return;
        }
        int version = NewHavenCoreConfig.TREE_CLEANUP_VERSION.get();
        if (version <= 0) {
            return; // inert
        }
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        if (level.dimension() != Level.OVERWORLD) {
            return;
        }
        if (chunk.getData(NewHavenCoreAttachments.CHUNK_TREE_CLEANUP_VERSION) >= version) {
            return; // already swept at this ruleset
        }
        // A Chunky pregen (nobody online) must not consume the sweep — cheap early-out before deferring.
        if (level.players().isEmpty()) {
            return;
        }
        ChunkPos cpos = chunk.getPos();
        // Defer: neighbour chunks + block views are reliable next tick, and edits off the load callback
        // are safe. Neighbour reads here also see the surrounding chunks a real visit has loaded.
        level.getServer().execute(() -> {
            if (!level.hasChunk(cpos.x, cpos.z)) {
                return;
            }
            if (!playerWithinView(level, cpos)) {
                return; // a distant force-load, not a real visit — stay eligible
            }
            LevelChunk loaded = level.getChunk(cpos.x, cpos.z);
            if (loaded.getData(NewHavenCoreAttachments.CHUNK_TREE_CLEANUP_VERSION) >= version) {
                return; // raced another load
            }
            loaded.setData(NewHavenCoreAttachments.CHUNK_TREE_CLEANUP_VERSION, version);
            sweep(level, loaded);
        });
    }

    /** A player within view distance of the chunk — i.e. this chunk loaded because they are there. */
    private static boolean playerWithinView(ServerLevel level, ChunkPos cpos) {
        int range = level.getServer().getPlayerList().getViewDistance() + 1;
        for (ServerPlayer player : level.players()) {
            ChunkPos pc = player.chunkPosition();
            if (Math.abs(pc.x - cpos.x) <= range && Math.abs(pc.z - cpos.z) <= range) {
                return true;
            }
        }
        return false;
    }

    private static boolean isLeaf(BlockState s) {
        return s.is(BlockTags.LEAVES) || s.getBlock() instanceof DynamicLeavesBlock;
    }

    /** Live-world classifier over the center chunk and its already-loaded neighbours, with a cache. */
    private static final class Grid implements TreeArtifactCleanupCore.KindSource {
        private final ServerChunkCache source;
        private final int minY, maxY;
        private final Long2IntOpenHashMap cache = new Long2IntOpenHashMap();
        private final BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();

        Grid(ServerLevel level) {
            this.source = level.getChunkSource();
            this.minY = level.getMinBuildHeight();
            this.maxY = level.getMaxBuildHeight();
            this.cache.defaultReturnValue(-1);
        }

        @Override
        public int kindAt(int x, int y, int z) {
            long key = pack(x, y, z);
            int c = cache.get(key);
            if (c != -1) {
                return c;
            }
            int k;
            if (y < minY) {
                k = GROUND; // below world = solid
            } else if (y >= maxY) {
                k = TreeArtifactCleanupCore.AIR;
            } else {
                LevelChunk ch = source.getChunkNow(x >> 4, z >> 4);
                if (ch == null) {
                    k = UNKNOWN; // unloaded neighbour — do not force-load
                } else {
                    BlockState s = ch.getBlockState(mp.set(x, y, z));
                    if (s.isAir()) {
                        k = TreeArtifactCleanupCore.AIR;
                    } else if (TreeHelper.isBranch(s)) {
                        k = BRANCH;
                    } else if (isLeaf(s)) {
                        k = LEAF;
                    } else if (s.is(BlockTags.LOGS)) {
                        k = K_LOG;
                    } else {
                        k = GROUND; // any other non-air block is support / terrain
                    }
                }
            }
            cache.put(key, k);
            return k;
        }
    }

    private static void sweep(ServerLevel level, LevelChunk chunk) {
        LongArrayList woodSeeds = new LongArrayList();
        LongArrayList leafSeeds = new LongArrayList();
        collectSeeds(chunk, woodSeeds, leafSeeds);
        if (woodSeeds.isEmpty() && leafSeeds.isEmpty()) {
            return;
        }

        Grid grid = new Grid(level);
        LongOpenHashSet visitedWood = new LongOpenHashSet();
        LongArrayList removeBranches = new LongArrayList();
        for (long seed : woodSeeds) {
            if (!visitedWood.contains(seed)) {
                TreeArtifactCleanupCore.classifyWoodComponent(grid, seed, visitedWood, removeBranches);
            }
        }
        LongOpenHashSet orphanBranches = new LongOpenHashSet(removeBranches);

        int radius = NewHavenCoreConfig.TREE_CLEANUP_SUPPORT_RADIUS.get();
        LongOpenHashSet visitedLeaf = new LongOpenHashSet();
        LongArrayList removeLeaves = new LongArrayList();
        for (long seed : leafSeeds) {
            if (!visitedLeaf.contains(seed)) {
                TreeArtifactCleanupCore.classifyLeafComponent(grid, seed, radius, visitedLeaf, orphanBranches, removeLeaves);
            }
        }

        if (removeBranches.isEmpty() && removeLeaves.isEmpty()) {
            return;
        }
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (long p : removeBranches) {
            level.setBlock(mp.set(ux(p), uy(p), uz(p)), air, EDIT_FLAGS);
        }
        for (long p : removeLeaves) {
            level.setBlock(mp.set(ux(p), uy(p), uz(p)), air, EDIT_FLAGS);
        }
        LOG.info("[newhaven_core] tree-artifact cleanup at chunk {} {}: removed {} floating branch + {} orphan leaf blocks",
                chunk.getPos().x, chunk.getPos().z, removeBranches.size(), removeLeaves.size());
    }

    /** Collect this chunk's branch/log and leaf blocks as flood-fill seeds, skipping bare sections. */
    private static void collectSeeds(LevelChunk chunk, LongArrayList woodSeeds, LongArrayList leafSeeds) {
        int minSection = chunk.getMinSection();
        LevelChunkSection[] sections = chunk.getSections();
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section.hasOnlyAir()
                    || !section.maybeHas(s -> TreeHelper.isBranch(s) || isLeaf(s) || s.is(BlockTags.LOGS))) {
                continue; // palette-level skip
            }
            int baseY = SectionPos.sectionToBlockCoord(minSection + i);
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState s = section.getBlockState(x, y, z);
                        long p = pack(baseX + x, baseY + y, baseZ + z);
                        if (TreeHelper.isBranch(s) || s.is(BlockTags.LOGS)) {
                            woodSeeds.add(p);
                        } else if (isLeaf(s)) {
                            leafSeeds.add(p);
                        }
                    }
                }
            }
        }
    }
}
