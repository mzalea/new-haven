package com.newhaven.core;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real-world blocks, actual portal destination methods/mixins, and serialized player attachments. */
@GameTestHolder(NewHavenCoreMod.MOD_ID)
@PrefixGameTestTemplate(false)
public class PortalSafetyGameTests {
    @GameTest(template = "newhavencoregametests.arena", timeoutTicks = 400)
    public void safeLandingsFramesRoutingAndPersistence(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<? extends String> oldBorder = List.copyOf(NewHavenCoreConfig.BORDER_OVERWORLD_POINTS.get());
        List<? extends String> oldNetherBorder = List.copyOf(NewHavenCoreConfig.BORDER_NETHER_POINTS.get());
        int oldX = NewHavenCoreConfig.PORTAL_ORIGIN_X.get(), oldZ = NewHavenCoreConfig.PORTAL_ORIGIN_Z.get();
        BlockPos oldSpawn = level.getSharedSpawnPos();
        float oldSpawnAngle = level.getSharedSpawnAngle();
        double oldBorderX = level.getWorldBorder().getCenterX(), oldBorderZ = level.getWorldBorder().getCenterZ();
        double oldBorderSize = level.getWorldBorder().getSize();
        try {
            NewHavenCoreConfig.BORDER_OVERWORLD_POINTS.set(List.of());
            NewHavenCoreConfig.BORDER_NETHER_POINTS.set(List.of());
            NewHavenCoreConfig.PORTAL_ORIGIN_X.set(0);
            NewHavenCoreConfig.PORTAL_ORIGIN_Z.set(0);
            PolygonBorders.reload();
            BlockPos base = helper.absolutePos(new BlockPos(5, 3, 5));
            prepareFloor(level, base, 5);
            ServerPlayer player = player(level, "portal-ground");
            Vec3 feet = Vec3.atBottomCenterOf(base);
            player.setPos(feet);
            helper.assertTrue(SafePortalLanding.safe(level, player, feet), "solid dry floor is safe");
            level.setBlock(base, Blocks.STONE.defaultBlockState(), 18);
            helper.assertFalse(SafePortalLanding.safe(level, player, feet), "body collision must be rejected");
            helper.assertTrue(SafePortalLanding.find(level, player, feet).isPresent(), "nearby supported exit found");
            level.setBlock(base, Blocks.LAVA.defaultBlockState(), 18);
            helper.assertFalse(SafePortalLanding.safe(level, player, feet), "lava must be rejected");
            level.setBlock(base, Blocks.AIR.defaultBlockState(), 18);
            level.setBlock(base.below(), Blocks.MAGMA_BLOCK.defaultBlockState(), 18);
            helper.assertFalse(SafePortalLanding.safe(level, player, feet), "damaging support rejected");
            level.setBlock(base.below(), Blocks.AIR.defaultBlockState(), 18);
            helper.assertFalse(SafePortalLanding.safe(level, player, feet), "unsupported landing rejected");
            level.setBlock(base.below(), Blocks.STONE.defaultBlockState(), 18);

            int x = base.getX(), z = base.getZ();
            level.getWorldBorder().setCenter(x, z);
            level.getWorldBorder().setSize(25000);
            PolygonBorderEvents.onServerStarted(new net.neoforged.neoforge.event.server.ServerStartedEvent(level.getServer()));
            helper.assertTrue(level.getWorldBorder().getSize() == 25000
                    && level.getWorldBorder().getCenterX() == x && level.getWorldBorder().getCenterZ() == z,
                    "feature startup preserves existing 25k vanilla border size and center");
            level.getWorldBorder().setCenter(oldBorderX, oldBorderZ);
            level.getWorldBorder().setSize(oldBorderSize);
            helper.assertTrue(level.getSharedSpawnPos().equals(oldSpawn), "feature startup preserves saved spawn");
            // Protect vanilla edges even when optional polygons are disabled.
            level.getWorldBorder().setCenter(x, z);
            level.getWorldBorder().setSize(20);
            var vanillaEdge = level.getPortalForcer().createPortal(base.offset(9, 0, 0), Direction.Axis.X);
            helper.assertTrue(vanillaEdge.isPresent()
                    && PolygonBorders.frameFits(level, vanillaEdge.get().minCorner, Direction.Axis.X),
                    "actual frame stays inside vanilla border with polygons off");
            level.getWorldBorder().setCenter(oldBorderX, oldBorderZ);
            level.getWorldBorder().setSize(oldBorderSize);
            prepareFloor(level, base, 5);
            NewHavenCoreConfig.BORDER_OVERWORLD_POINTS.set(square(x - 4, z - 4, x + 5, z + 5));
            PolygonBorders.reload();
            var packet = PolygonBorderPayload.forLevel(level);
            var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), level.registryAccess());
            try {
                PolygonBorderPayload.STREAM_CODEC.encode(buffer, packet);
                helper.assertTrue(PolygonBorderPayload.STREAM_CODEC.decode(buffer).equals(packet),
                        "server polygon payload round-trips exact dimension and vertices");
                buffer.clear();
                var empty = new PolygonBorderPayload(level.dimension().location(), List.of());
                PolygonBorderPayload.STREAM_CODEC.encode(buffer, empty);
                helper.assertTrue(PolygonBorderPayload.STREAM_CODEC.decode(buffer).vertices().isEmpty(),
                        "empty server payload clears prior polygon");
                buffer.clear();
                buffer.writeResourceLocation(level.dimension().location());
                buffer.writeVarInt(Integer.MAX_VALUE);
                boolean rejected = false;
                try { PolygonBorderPayload.STREAM_CODEC.decode(buffer); }
                catch (io.netty.handler.codec.DecoderException expected) { rejected = true; }
                helper.assertTrue(rejected, "unbounded network vertex allocations rejected");
            } finally { buffer.release(); }
            helper.assertTrue(PolygonBorders.frameFits(level, base, Direction.Axis.X), "central frame fits");
            helper.assertFalse(PolygonBorders.frameFits(level, base.offset(4, 0, 0), Direction.Axis.X),
                    "frame reaching beyond border rejected even if center inside");
            Vec3 corrected = SafePortalLanding.find(level, player, feet.add(10, 0, 0)).orElseThrow();
            helper.assertTrue(SafePortalLanding.safe(level, player, corrected), "clamped landing supported and inside");
            var created = level.getPortalForcer().createPortal(base.offset(4, 0, 0), Direction.Axis.X);
            helper.assertTrue(created.isPresent(), "actual vanilla forcer finds complete in-border frame");
            helper.assertTrue(PolygonBorders.frameFits(level, created.get().minCorner, Direction.Axis.X),
                    "actual created frame footprint remains inside border");
            NewHavenCoreConfig.BORDER_OVERWORLD_POINTS.set(square(x, z, x + 1, z + 1));
            PolygonBorders.reload();
            helper.assertTrue(level.getPortalForcer().createPortal(base, Direction.Axis.X).isEmpty(),
                    "narrow polygon fails closed before any portal creation");
            NewHavenCoreConfig.BORDER_OVERWORLD_POINTS.set(List.of(x + "," + z, (x + 0.1) + "," + z,
                    (x + 0.1) + "," + (z + 0.1), x + "," + (z + 0.1)));
            PolygonBorders.reload();
            helper.assertTrue(SafePortalLanding.find(level, player, feet.add(50, 0, 50)).isEmpty(),
                    "no valid dry supported landing fails closed");

            NewHavenCoreConfig.BORDER_OVERWORLD_POINTS.set(List.of());
            PolygonBorders.reload();
            prepareFloor(level, base, 5);
            BlockPos anchor = base.offset(2, 0, 0);
            level.setBlock(anchor, ElderPortalBlocks.ELDER_PORTAL.get().defaultBlockState(), 18);
            ServerLevel nether = level.getServer().getLevel(Level.NETHER);
            helper.assertTrue(nether != null, "Nether is available");
            ServerPlayer traveler = player(nether, "portal-return");
            // Randomized GameTest locations can exceed 30 million after x8 scaling.
            // Use the configurable origin so the real reversed route remains within world bounds.
            NewHavenCoreConfig.PORTAL_ORIGIN_X.set(x);
            NewHavenCoreConfig.PORTAL_ORIGIN_Z.set(z);
            BlockPos entry = BlockPos.containing(PortalCoordinates.scale(feet.x, x, x / 8.0, 8), 80,
                    PortalCoordinates.scale(feet.z, z, z / 8.0, 8));
            prepareFloor(nether, entry, 5);
            nether.setBlock(entry, Blocks.NETHER_PORTAL.defaultBlockState(), 18);
            traveler.setPos(Vec3.atBottomCenterOf(entry));
            player.setPos(Vec3.atBottomCenterOf(anchor));
            DimensionTransition elderOutbound = ElderPortalBlocks.ELDER_PORTAL.get().getPortalDestination(level, player, anchor);
            assertSafe(helper, player, elderOutbound, "Elder outbound retains vanilla scaling and safe landing");
            helper.assertTrue(Math.hypot(elderOutbound.pos().x - (anchor.getX() + 0.5) / 8.0,
                    elderOutbound.pos().z - (anchor.getZ() + 0.5) / 8.0) < 24,
                    "Elder uses absolute vanilla /8 coordinates despite a nonzero normal-portal pivot");
            helper.assertTrue(player.getData(NewHavenCoreAttachments.PLAYER_ELDER_PORTAL_ANCHOR)
                    .equals(Optional.of(anchor.asLong())), "successful Elder entry records exact anchor");
            helper.assertFalse(player.getData(NewHavenCoreAttachments.PLAYER_NORMAL_NETHER_TRIP), "Elder trip recorded");
            traveler.setData(NewHavenCoreAttachments.PLAYER_ELDER_PORTAL_ANCHOR, Optional.of(anchor.asLong()));
            traveler.setData(NewHavenCoreAttachments.PLAYER_NORMAL_NETHER_TRIP, false);
            DimensionTransition elderToNormal = ((NetherPortalBlock) Blocks.NETHER_PORTAL).getPortalDestination(nether, traveler, entry);
            assertSafe(helper, traveler, elderToNormal, "Elder to Normal returns safely to anchor");
            helper.assertTrue(elderToNormal.pos().distanceTo(Vec3.atBottomCenterOf(anchor)) < 3,
                    "Elder trip returns to original anchor");
            DimensionTransition elderToElder = ElderPortalBlocks.ELDER_PORTAL.get().getPortalDestination(nether, traveler, entry);
            assertSafe(helper, traveler, elderToElder, "Elder to Elder returns safely to anchor");

            CompoundTag saved = traveler.saveWithoutId(new CompoundTag());
            ServerPlayer restored = player(nether, "portal-restored");
            restored.load(saved);
            helper.assertTrue(restored.getData(NewHavenCoreAttachments.PLAYER_ELDER_PORTAL_ANCHOR)
                    .equals(Optional.of(anchor.asLong())), "anchor survives actual player NBT save/load");
            helper.assertFalse(restored.getData(NewHavenCoreAttachments.PLAYER_NORMAL_NETHER_TRIP),
                    "trip kind survives player NBT save/load");
            assertSafe(helper, restored, PortalReturnRouting.returnToAnchorOrSpawn(nether, restored, entry),
                    "restored trip routes to persisted anchor");

            level.setDefaultSpawnPos(base, 0);
            traveler.setData(NewHavenCoreAttachments.PLAYER_ELDER_PORTAL_ANCHOR, Optional.empty());
            assertSafe(helper, traveler, ElderPortalBlocks.ELDER_PORTAL.get().getPortalDestination(nether, traveler, entry),
                    "Normal to Elder without anchor uses safe world spawn");
            traveler.setData(NewHavenCoreAttachments.PLAYER_ELDER_PORTAL_ANCHOR, Optional.of(base.offset(4, 0, 0).asLong()));
            assertSafe(helper, traveler, PortalReturnRouting.returnToAnchorOrSpawn(nether, traveler, entry),
                    "removed anchor safely falls back to spawn");
            helper.assertTrue(traveler.getData(NewHavenCoreAttachments.PLAYER_ELDER_PORTAL_ANCHOR).isEmpty(),
                    "removed anchor is cleared");

            // Exercise the actual ordinary-portal mixins in both directions with real nearby exits.
            level.setBlock(base, Blocks.NETHER_PORTAL.defaultBlockState(), 18);
            player.setPos(feet);
            DimensionTransition outbound = ((NetherPortalBlock) Blocks.NETHER_PORTAL).getPortalDestination(level, player, base);
            assertSafe(helper, player, outbound, "ordinary outbound portal exit");
            helper.assertTrue(player.getData(NewHavenCoreAttachments.PLAYER_NORMAL_NETHER_TRIP), "normal trip marked");
            helper.assertTrue(outbound.pos().distanceTo(Vec3.atBottomCenterOf(entry)) < 4,
                    "normal Overworld to Nether uses reversed x8 coordinates");
            traveler.setData(NewHavenCoreAttachments.PLAYER_NORMAL_NETHER_TRIP, true);
            DimensionTransition inbound = ((NetherPortalBlock) Blocks.NETHER_PORTAL).getPortalDestination(nether, traveler, entry);
            assertSafe(helper, traveler, inbound, "Normal to Normal return");
            helper.assertTrue(inbound.pos().distanceTo(feet) < 4, "normal return uses reciprocal coordinates");
            helper.succeed();
        } finally {
            NewHavenCoreConfig.BORDER_OVERWORLD_POINTS.set(oldBorder);
            NewHavenCoreConfig.BORDER_NETHER_POINTS.set(oldNetherBorder);
            NewHavenCoreConfig.PORTAL_ORIGIN_X.set(oldX);
            NewHavenCoreConfig.PORTAL_ORIGIN_Z.set(oldZ);
            level.setDefaultSpawnPos(oldSpawn, oldSpawnAngle);
            level.getWorldBorder().setCenter(oldBorderX, oldBorderZ);
            level.getWorldBorder().setSize(oldBorderSize);
            PolygonBorders.reload();
        }
    }

    private static void assertSafe(GameTestHelper helper, ServerPlayer entity, DimensionTransition transition, String message) {
        helper.assertTrue(transition != null, message + ": transition exists");
        helper.assertTrue(transition.newLevel().dimension() != entity.level().dimension(),
                message + ": crosses to the opposite dimension");
        helper.assertTrue(SafePortalLanding.safe(transition.newLevel(), entity, transition.pos()), message);
    }

    private static List<String> square(int x0, int z0, int x1, int z1) {
        return List.of(x0 + "," + z0, x1 + "," + z0, x1 + "," + z1, x0 + "," + z1);
    }

    private static ServerPlayer player(ServerLevel level, String name) {
        return FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
    }

    private static void prepareFloor(ServerLevel level, BlockPos base, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                level.setBlock(base.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 18);
                for (int dy = 0; dy <= 4; dy++) level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 18);
            }
        }
    }
}
