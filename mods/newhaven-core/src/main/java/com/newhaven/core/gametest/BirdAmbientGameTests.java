package com.newhaven.core.gametest;

import com.newhaven.core.BirdAmbientGoal;
import com.newhaven.core.BirdScoutGoal;
import com.newhaven.gooddog.HomeMarkerInteractions;
import com.newhaven.gooddog.BirdDetectionPayload;
import com.newhaven.gooddog.BirdDetectionClearPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("newhaven_bird_ambient")
@PrefixGameTestTemplate(false)
public class BirdAmbientGameTests {
    @GameTest(template = "arena", timeoutTicks = 300)
    public void nativeBirdLeavesPerchFliesLocallyAndStopsWhenParked(GameTestHelper h) {
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "bird-flight-test"), false);
        var owner = new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                cookie.gameProfile(), cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel = new io.netty.channel.embedded.EmbeddedChannel(connection);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        owner.server.getPlayerList().placeNewPlayer(connection, owner, cookie);
        owner.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 1, 5))));
        var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("naturalist:bird"));
        h.assertTrue(type != EntityType.PIG, "run with -PnaturalistTestJar=<pinned jar>");
        var bird = (TamableAnimal) h.spawn(type, new BlockPos(5, 2, 5));
        bird.setTame(true, true);
        bird.setOwnerUUID(owner.getUUID());
        HomeMarkerInteractions.adoptPet(owner, bird);
        var threat = h.spawn(EntityType.HUSK, new BlockPos(8, 1, 8));
        threat.setNoAi(true);
        threat.setInvulnerable(true);
        var ambient = bird.goalSelector.getAvailableGoals().stream().map(g -> g.getGoal())
                .filter(g -> g instanceof BirdAmbientGoal).map(g -> (BirdAmbientGoal) g).findFirst().orElseThrow();
        var scout = bird.goalSelector.getAvailableGoals().stream().map(g -> g.getGoal())
                .filter(g -> g instanceof BirdScoutGoal).map(g -> (BirdScoutGoal) g).findFirst().orElseThrow();
        var nativeWander = bird.goalSelector.getAvailableGoals().stream().map(g -> g.getGoal())
                .filter(g -> g.getClass().getName().endsWith("Bird$BirdWanderGoal")).findFirst().orElseThrow();
        h.assertTrue(!nativeWander.canUse(), "pinned Naturalist wander excludes tame birds");
        h.assertTrue(bird.getNavigation() instanceof FlyingPathNavigation, "uses actual Naturalist flying navigation");
        h.assertTrue(scout.canUse(), "registered standing bird detects without deployment");
        h.assertTrue(bird.startRiding(owner, true), "start with actual head passenger");
        Vec3[] afterPerch = new Vec3[1];
        h.runAtTickTime(120, () -> {
            h.assertTrue(!bird.isPassenger(), "head perch expires in five seconds");
            afterPerch[0] = bird.position();
        });
        h.runAtTickTime(240, () -> {
            h.assertTrue(!bird.isPassenger(), "cooldown prevents immediate remount");
            h.assertTrue(bird.position().distanceToSqr(afterPerch[0]) > 0.5, "native navigation actually moves bird");
            h.assertTrue(bird.distanceToSqr(owner) < 144, "ambient flight remains local");
            var packets = drainPayloads(channel);
            h.assertTrue(packets.stream().anyMatch(p -> p instanceof BirdDetectionPayload detection
                    && detection.birdId().equals(bird.getUUID())
                    && detection.dimension().equals(bird.level().dimension().location())
                    && detection.x() == threat.getBlockX() && detection.z() == threat.getBlockZ()),
                    "actual server connection receives this bird's visible-threat payload");
            bird.setOrderedToSit(true);
            h.assertTrue(!ambient.canUse() && !scout.canUse(), "park gates both flight and detections");
        });
        h.runAtTickTime(250, () -> {
            h.assertTrue(bird.getNavigation().isDone(), "parking stops actual navigation");
            h.assertTrue(drainPayloads(channel).stream().anyMatch(p -> p instanceof BirdDetectionClearPayload clear
                    && clear.birdId().equals(bird.getUUID())), "park emits source-specific clear packet");
            h.succeed();
        });
    }

    private static java.util.List<net.minecraft.network.protocol.common.custom.CustomPacketPayload> drainPayloads(
            io.netty.channel.embedded.EmbeddedChannel channel) {
        channel.runPendingTasks();
        var payloads = new java.util.ArrayList<net.minecraft.network.protocol.common.custom.CustomPacketPayload>();
        Object packet;
        while ((packet = channel.readOutbound()) != null) {
            if (packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom) {
                payloads.add(custom.payload());
            }
        }
        return payloads;
    }
}
