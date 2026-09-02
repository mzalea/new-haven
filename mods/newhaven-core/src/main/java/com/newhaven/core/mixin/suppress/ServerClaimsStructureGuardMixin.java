package com.newhaven.core.mixin.suppress;

import com.newhaven.core.NewHavenCoreConfig;
import com.newhaven.core.StructureClaimGuard;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import xaero.pac.common.claims.result.api.ClaimResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Refuses Open Parties and Claims land claims on chunks that overlap a shared / progression-critical
 * structure (see {@link StructureClaimGuard}). Every live claim -- a single chunk or a drag-area, from
 * the map GUI or the {@code /openpac} command -- funnels through OPAC's private {@code tryToClaimHelper}
 * per chunk, so one HEAD inject there covers all claim routes. Loading claims from disk calls the lower
 * {@code claim(...)} directly and never reaches this method, so saved claims are untouched.
 *
 * <p>The two chunk-coordinate ints are the 2nd and 3rd of the five-int block: {@code tryToClaimHelper(
 * dimension, player, subConfig, chunkX, chunkZ, playerChunkX, playerChunkZ, ...)} (confirmed against the
 * {@code tryToClaimTyped}/{@code tryClaimActionOverArea} call sites in OPAC h4aUy171). When the chunk is
 * blocked we short-circuit with a {@link ClaimResult.Type#NO_SERVER_PERMISSION} result -- OPAC's own
 * "you can't claim here" path -- so the player gets a clean refusal and, in a drag-area, only the
 * structure chunks are refused while the surrounding land still claims.
 *
 * <p>{@code @Pseudo} + string target + {@code require = 0}/{@code expect = 0} (via the suppress mixin
 * config) keep this a clean no-op if OPAC is absent or its bytecode shifts. {@link StructureClaimGuard}
 * fails open on every uncertainty, and the whole guard is gated by
 * {@link NewHavenCoreConfig#STRUCTURE_CLAIM_GUARD_ENABLED}. Server-side.
 */
@Pseudo
@Mixin(targets = "xaero.pac.common.server.claims.ServerClaimsManager", remap = false)
public abstract class ServerClaimsStructureGuardMixin {

    @Shadow(remap = false)
    private MinecraftServer server;

    @Inject(
            method = "tryToClaimHelper",
            at = @At("HEAD"),
            cancellable = true,
            require = 0,
            expect = 0,
            remap = false)
    private void newhaven_core$guardStructureChunk(
            ResourceLocation dimension,
            UUID player,
            int subConfig,
            int chunkX,
            int chunkZ,
            int playerChunkX,
            int playerChunkZ,
            boolean forceload,
            boolean bypassLimits,
            boolean server_,
            int claimLimit,
            CallbackInfoReturnable<ClaimResult<?>> cir) {
        if (StructureClaimGuard.isClaimBlocked(server, dimension, chunkX, chunkZ)) {
            cir.setReturnValue(new ClaimResult<>(null, ClaimResult.Type.NO_SERVER_PERMISSION));
        }
    }
}
