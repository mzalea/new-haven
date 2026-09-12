package com.newhaven.core.gametest;

import com.newhaven.core.BirdAmbientGoal;
import com.newhaven.gooddog.HomeMarkerInteractions;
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
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        owner.server.getPlayerList().placeNewPlayer(connection, owner, cookie);
        owner.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 1, 5))));
        var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("naturalist:bird"));
        h.assertTrue(type != EntityType.PIG, "run with -PnaturalistTestJar=<pinned jar>");
        var bird = (TamableAnimal) h.spawn(type, new BlockPos(5, 2, 5));
        bird.setTame(true, true);
        bird.setOwnerUUID(owner.getUUID());
        HomeMarkerInteractions.adoptPet(owner, bird);
        var ambient = bird.goalSelector.getAvailableGoals().stream().map(g -> g.getGoal())
                .filter(g -> g instanceof BirdAmbientGoal).map(g -> (BirdAmbientGoal) g).findFirst().orElseThrow();
        var nativeWander = bird.goalSelector.getAvailableGoals().stream().map(g -> g.getGoal())
                .filter(g -> g.getClass().getName().endsWith("Bird$BirdWanderGoal")).findFirst().orElseThrow();
        h.assertTrue(!nativeWander.canUse(), "pinned Naturalist wander excludes tame birds");
        h.assertTrue(bird.getNavigation() instanceof FlyingPathNavigation, "uses actual Naturalist flying navigation");
        h.assertTrue(ambient.canUse(), "a registered standing bird flies");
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
            bird.setOrderedToSit(true);
            h.assertTrue(!ambient.canUse(), "park gates flight");
        });
        h.runAtTickTime(250, () -> {
            h.assertTrue(bird.getNavigation().isDone(), "parking stops actual navigation");
            h.succeed();
        });
    }

    @GameTest(template = "arena", timeoutTicks = 200)
    public void movingOwnerKeepsBirdAirborneAndStationaryOwnerLetsItSettle(GameTestHelper h) {
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "bird-airborne-test"), false);
        var owner = new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                cookie.gameProfile(), cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        owner.server.getPlayerList().placeNewPlayer(connection, owner, cookie);
        owner.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 1, 5))));
        var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("naturalist:bird"));
        h.assertTrue(type != EntityType.PIG, "run with -PnaturalistTestJar=<pinned jar>");
        var bird = (TamableAnimal) h.spawn(type, new BlockPos(5, 2, 5));
        bird.setTame(true, true);
        bird.setOwnerUUID(owner.getUUID());
        HomeMarkerInteractions.adoptPet(owner, bird);
        var ambient = bird.goalSelector.getAvailableGoals().stream().map(g -> g.getGoal())
                .filter(g -> g instanceof BirdAmbientGoal).map(g -> (BirdAmbientGoal) g).findFirst().orElseThrow();

        // A walking owner (~0.15 blocks/tick) is above the stationary threshold: the bird must never settle,
        // and a forced head perch is dropped on the very next tick. Re-apply the velocity each tick so it
        // does not decay to a "stopped" reading before tickPerch samples it.
        for (int t = 0; t < 30; t++) {
            h.runAtTickTime(t, () -> {
                owner.setDeltaMovement(0.15, 0.0, 0.0);
                owner.hasImpulse = true;
            });
        }
        h.runAtTickTime(2, () -> {
            h.assertTrue(!ambient.ownerSettled(), "a moving owner never counts as settled");
            h.assertTrue(bird.startRiding(owner, true), "start with a forced head passenger");
        });
        h.runAtTickTime(10, () ->
                h.assertTrue(!bird.isPassenger(), "bird is taken off a moving owner's head almost immediately"));

        // Owner stops: after the settle window the bird is allowed to settle again.
        for (int t = 30; t < 120; t++) {
            h.runAtTickTime(t, () -> owner.setDeltaMovement(Vec3.ZERO));
        }
        h.runAtTickTime(100, () -> {
            h.assertTrue(ambient.ownerSettled(), "a stopped owner settles after the configured window");
            h.succeed();
        });
    }
}
