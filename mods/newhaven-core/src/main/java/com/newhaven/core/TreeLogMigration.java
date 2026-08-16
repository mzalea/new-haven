package com.newhaven.core;

import com.dtteam.dynamictrees.api.network.MapSignal;
import com.dtteam.dynamictrees.block.branch.BranchBlock;
import com.dtteam.dynamictrees.block.soil.SpeciesBlockEntity;
import com.dtteam.dynamictrees.systems.nodemapper.TransformNode;
import com.dtteam.dynamictrees.tree.TreeHelper;
import com.dtteam.dynamictrees.tree.family.Family;
import com.dtteam.dynamictrees.tree.species.Species;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * Lazy in-world migration for Dynamic Trees whose species was repointed to a different wood.
 *
 * <p>When a species' family changes in the tree pack (e.g. marula moved from the spruce-logged
 * {@code nh_blackpine} family to {@code dynamictrees:acacia}), trees already placed keep their old
 * trunk blocks — DT records the species only in the base (rooty soil), not in each branch. On chunk
 * load this finds the rooty-soil blocks, reads that stored species, and if the standing trunk belongs
 * to a different family than the species now maps to, runs DT's own transform: every branch is re-set
 * to the current family's branch at the same radius (shape preserved) and the leaves are re-skinned.
 * The tree then drops — and looks like — the right wood, no replanting. Reading the species from the
 * soil is what lets trees that shared a branch block still convert correctly, one species at a time.
 *
 * <p>Rooty soil is found by scanning the chunk's block <em>states</em> (present at load), then the
 * species read + transform are deferred to the next tick — the soil's {@link SpeciesBlockEntity} is
 * reliably populated by then and editing blocks off the load callback is safe.
 *
 * <p>Idempotent and self-limiting: a tree already on its species' family is skipped, so each tree pays
 * the cost once, spread out as the world is explored. Server-side; config-gated. All Dynamic Trees API
 * is reached only after {@link #dtPresent()}, so the handler is class-load-safe when DT is absent.
 */
public final class TreeLogMigration {

    private static final Logger LOG = LogUtils.getLogger();
    /** DT's tag of every rooty-soil variant (a tree's base). Referenced by id — no DT class needed. */
    private static final TagKey<Block> ROOTY_SOIL = TagKey.create(
            Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("dynamictrees", "rooty_soil"));
    private static Boolean dtLoaded;

    private TreeLogMigration() {}

    private static boolean dtPresent() {
        if (dtLoaded == null) {
            dtLoaded = ModList.get().isLoaded("dynamictrees");
        }
        return dtLoaded;
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        // No Dynamic Trees type is referenced in this method body — only after the dtPresent() gate.
        if (!NewHavenCoreConfig.TREE_MIGRATION_ENABLED.get() || !dtPresent()) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        migrateChunk(level, chunk);
    }

    /** Find every rooty soil in {@code chunk} by block state, then convert stale trees next tick. */
    private static void migrateChunk(ServerLevel level, LevelChunk chunk) {
        List<BlockPos> roots = collectRootySoil(chunk);
        if (roots.isEmpty()) {
            return;
        }
        // Defer: the SpeciesBlockEntity is reliably present next tick, and block edits are safe off the
        // chunk-load callback.
        level.getServer().execute(() -> {
            for (BlockPos rootPos : roots) {
                migrate(level, rootPos);
            }
        });
    }

    /** Scan block states section-by-section for rooty soil — reliable at load (block entities are not). */
    private static List<BlockPos> collectRootySoil(LevelChunk chunk) {
        List<BlockPos> roots = new ArrayList<>();
        int minSection = chunk.getMinSection();
        LevelChunkSection[] sections = chunk.getSections();
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(ROOTY_SOIL))) {
                continue; // palette-level skip
            }
            int baseY = SectionPos.sectionToBlockCoord(minSection + i);
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (section.getBlockState(x, y, z).is(ROOTY_SOIL)) {
                            roots.add(new BlockPos(baseX + x, baseY + y, baseZ + z));
                        }
                    }
                }
            }
        }
        return roots;
    }

    /** Transform the tree rooted at {@code rootPos} to its species' current family if they differ. */
    static boolean migrate(ServerLevel level, BlockPos rootPos) {
        if (!(level.getBlockEntity(rootPos) instanceof SpeciesBlockEntity soil)) {
            return false;
        }
        Species species = soil.getSpecies();
        if (species == null || species == Species.NULL_SPECIES) {
            return false;
        }
        Family target = species.getFamily();
        if (target == null) {
            return false;
        }
        // Read the current trunk family from the branch directly above the root.
        BlockState above = level.getBlockState(rootPos.above());
        BranchBlock trunk = TreeHelper.getBranch(above);
        if (trunk == null) {
            return false; // no trunk (sapling / stump) — nothing to convert
        }
        Family current = trunk.getFamily();
        if (current == target) {
            return false; // already the right wood — idempotent skip
        }
        // A species carrying the OLD family satisfies TransformNode's family check; the destination is
        // this very species, so its identity is kept and only the wood (family) is rebuilt.
        Species fromSpecies = current.getCommonSpecies();
        if (fromSpecies == null || fromSpecies == Species.NULL_SPECIES) {
            return false;
        }
        MapSignal signal = new MapSignal(new TransformNode(fromSpecies, species));
        TreeHelper.startAnalysisFromRoot(level, rootPos, signal);
        LOG.info("[newhaven_core] tree-log migration: {} at {} rebuilt {} -> {}",
                species.getRegistryName(), rootPos, current.getRegistryName(), target.getRegistryName());
        return true;
    }
}
