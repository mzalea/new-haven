package com.newhaven.core;

import com.mojang.logging.LogUtils;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.slf4j.Logger;

/**
 * Decides whether an Open Parties and Claims land claim should be refused because the target chunk
 * overlaps a shared / progression-critical structure (see {@link NewHavenCoreConfig#STRUCTURE_CLAIM_BLOCKLIST}).
 * The OPAC claim mixin ({@code mixin.suppress.ServerClaimsStructureGuardMixin}) is a thin shim that
 * defers here so the real logic stays testable and the mixin degrades to a no-op if OPAC shifts.
 *
 * <p>Fails <em>open</em> on every uncertainty — if the level, chunk, or structure data isn't cheaply
 * available, the claim is allowed. This guard only ever <em>refuses</em> a claim it is certain sits on a
 * blocked structure; it never blocks on a guess. In particular the target chunk is only inspected when
 * it is already loaded ({@link net.minecraft.server.level.ServerChunkCache#getChunkNow}); a claim from
 * the map GUI over unloaded terrain is allowed rather than force-loading chunks mid-claim.
 */
public final class StructureClaimGuard {

    private static final Logger LOGGER = LogUtils.getLogger();

    private StructureClaimGuard() {}

    /**
     * The configured blocklist as a resolved id set. Rebuilt when the underlying config list changes
     * (cheap identity check on the backing list), so a {@code /reload}-style config edit is picked up
     * without a restart and the parse happens once, not per claim.
     */
    private static volatile List<? extends String> cachedRaw;
    private static volatile Set<ResourceLocation> cachedIds = Set.of();

    /** Parse the config blocklist into a {@link ResourceLocation} set. Invalid ids are dropped with a warning. */
    public static Set<ResourceLocation> parseBlocklist(List<? extends String> raw) {
        Set<ResourceLocation> ids = new HashSet<>();
        for (String entry : raw) {
            ResourceLocation id = ResourceLocation.tryParse(entry);
            if (id == null) {
                LOGGER.warn("Ignoring malformed structure id in claim blocklist: '{}'", entry);
            } else {
                ids.add(id);
            }
        }
        return Set.copyOf(ids);
    }

    private static Set<ResourceLocation> blockedIds() {
        List<? extends String> raw = NewHavenCoreConfig.STRUCTURE_CLAIM_BLOCKLIST.get();
        if (raw != cachedRaw) {
            cachedIds = parseBlocklist(raw);
            cachedRaw = raw;
        }
        return cachedIds;
    }

    /**
     * True if a claim of this chunk should be refused: the guard is on, the blocklist is non-empty, the
     * dimension resolves to a live level, the chunk is already loaded, and it carries a structure
     * reference or start whose id is on the blocklist. Any miss returns false (allow the claim).
     */
    public static boolean isClaimBlocked(MinecraftServer server, ResourceLocation dimension, int chunkX, int chunkZ) {
        if (server == null || !NewHavenCoreConfig.STRUCTURE_CLAIM_GUARD_ENABLED.get()) {
            return false;
        }
        Set<ResourceLocation> blocked = blockedIds();
        if (blocked.isEmpty()) {
            return false;
        }
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        if (level == null) {
            return false;
        }
        // Non-blocking: only inspect a chunk that is already resident. A claim over unloaded terrain is
        // allowed rather than paying a synchronous generation just to check it.
        ChunkAccess chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        if (chunk == null || !chunk.getPersistedStatus().isOrAfter(ChunkStatus.STRUCTURE_REFERENCES)) {
            return false;
        }
        Registry<Structure> structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        BlockPos center = new ChunkPos(chunkX, chunkZ).getMiddleBlockPosition(level.getMinBuildHeight());
        for (Structure structure : level.structureManager().getAllStructuresAt(center).keySet()) {
            ResourceLocation id = structures.getKey(structure);
            if (id != null && blocked.contains(id)) {
                return true;
            }
        }
        return false;
    }
}
