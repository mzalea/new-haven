package com.newhaven.core.gametest;

import com.mojang.authlib.GameProfile;
import com.newhaven.core.ThrasherBoatHuntGoal;
import com.newhaven.core.ThrasherDolphinAccess;
import com.newhaven.core.ThrasherDolphinEvents;
import com.newhaven.core.ThrasherDolphinFleeGoal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Optional real-UA rig; uses the existing GameTest harness, not a replacement gameplay test suite. */
@GameTestHolder("newhaven_thrasher")
@PrefixGameTestTemplate(false)
public class ThrasherDolphinGameTests {
    private static final List<String> VARIANTS = List.of("thrasher", "great_thrasher");

    @GameTest(template = "basin")
    public void sphericalRangeAndHysteresisBothVariants(GameTestHelper helper) {
        var fixtures = VARIANTS.stream().map(id -> fixture(helper, id)).toList();
        helper.runAfterDelay(3, () -> {
            for (var f : fixtures) {
                move(helper, f.dolphin, 17, 3, 17); // cube includes it; 3D sphere does not
                helper.assertFalse(ThrasherDolphinEvents.isRepelled(f.mob), "diagonal outside radius: " + f.id);
                move(helper, f.dolphin, 20, 3, 8);
                helper.assertTrue(ThrasherDolphinEvents.isRepelled(f.mob), "exact 12-block boundary: " + f.id);
                move(helper, f.dolphin, 23.9, 3, 8);
                helper.assertTrue(ThrasherDolphinEvents.isRepelled(f.mob), "retain fear inside exit radius: " + f.id);
                move(helper, f.dolphin, 24.1, 3, 8);
                helper.assertFalse(ThrasherDolphinEvents.isRepelled(f.mob), "release beyond exit radius: " + f.id);
                move(helper, f.dolphin, 20.1, 3, 8);
                helper.assertFalse(ThrasherDolphinEvents.isRepelled(f.mob), "no remembered aura/reacquisition outside 12: " + f.id);
                move(helper, f.dolphin, 11, 3, 8);
                helper.assertTrue(ThrasherDolphinEvents.isRepelled(f.mob), "reacquire: " + f.id);
                f.dolphin.discard();
                helper.assertFalse(ThrasherDolphinEvents.isRepelled(f.mob), "removed dolphin releases fear: " + f.id);
                ThrasherDolphinEvents.onJoin(new EntityJoinLevelEvent(f.mob, helper.getLevel()));
                long goals = f.mob.goalSelector.getAvailableGoals().stream()
                        .filter(g -> g.getGoal() instanceof ThrasherDolphinFleeGoal).count();
                helper.assertTrue(goals == 1, "rejoin must not duplicate flee goals: " + f.id);
                f.mob.discard();
            }
            helper.succeed();
        });
    }

    @GameTest(template = "basin")
    public void suppressTargetsGrabsDamageAndBoatRamBothVariants(GameTestHelper helper) {
        var fixtures = VARIANTS.stream().map(id -> fixture(helper, id)).toList();
        helper.runAfterDelay(3, () -> {
            for (var f : fixtures) {
                var profile = new GameProfile(UUID.nameUUIDFromBytes(("dolphin-" + f.id).getBytes(java.nio.charset.StandardCharsets.UTF_8)), "dolphin-test");
                // FakePlayer deliberately refuses startRiding. Use a real player with its no-op test connection.
                var rider = new net.minecraft.server.level.ServerPlayer(helper.getLevel().getServer(),
                        helper.getLevel(), profile, net.minecraft.server.level.ClientInformation.createDefault());
                rider.connection = FakePlayerFactory.get(helper.getLevel(), profile).connection;
                Vec3 origin = helper.absoluteVec(new Vec3(8, 8, 8));
                Boat boat = new Boat(helper.getLevel(), origin.x, origin.y, origin.z);
                helper.getLevel().addFreshEntity(boat);
                rider.moveTo(origin.x, origin.y + 0.5, origin.z);
                move(helper, f.mob, 8, 6, 8);
                helper.assertTrue(rider.startRiding(boat, true), "fixture rider boards boat");
                var hunt = new ThrasherBoatHuntGoal(f.mob);
                helper.assertTrue(hunt.canUse(), "baseline boat hunt starts without dolphin: " + f.id);
                hunt.start();
                move(helper, f.dolphin, 11, 3, 8);
                helper.assertFalse(hunt.canContinueToUse(), "dolphin interrupts boat charge: " + f.id);
                hunt.tick(); // dolphin arrived inside ram distance, before the next selector tick
                helper.assertTrue(rider.getVehicle() == boat, "no fear-time ejection: " + f.id);
                helper.assertFalse(hunt.canUse(), "no boat reacquisition: " + f.id);
                f.mob.setTarget(rider);
                helper.assertTrue(f.mob.getTarget() == null, "sonar/contact target change rejected: " + f.id);
                f.dolphin.setTarget(f.mob);
                helper.assertTrue(f.dolphin.getTarget() == null, "dolphins repel rather than retaliate: " + f.id);
                var victim = helper.spawn(EntityType.COW, new BlockPos(10, 3, 8));
                float health = victim.getHealth();
                victim.hurt(helper.getLevel().damageSources().mobAttack(f.mob), 4);
                helper.assertTrue(victim.getHealth() == health, "damage backstop closes tick races: " + f.id);
                rider.stopRiding();
                helper.assertFalse(rider.startRiding(f.mob, true), "fear-time grab blocked: " + f.id);

                move(helper, f.dolphin, 25, 3, 8);
                helper.assertFalse(ThrasherDolphinEvents.isRepelled(f.mob), "fear released for grab setup");
                f.mob.setTarget(rider);
                helper.assertTrue(rider.startRiding(f.mob, true), "baseline grabbed passenger fixture: " + f.id);
                setDetectionPoint(helper, f.mob);
                move(helper, f.dolphin, 11, 3, 8);
                ThrasherDolphinEvents.clearHunt(f.mob);
                helper.assertFalse(f.mob.isVehicle(), "already grabbed victim released: " + f.id);
                helper.assertTrue(f.mob.getTarget() == null, "old target cleared: " + f.id);
                helper.assertTrue(f.mob instanceof ThrasherDolphinAccess, "optional mixin applied to published jar: " + f.id);
                helper.assertTrue(detectionPoint(f.mob).isEmpty(), "upstream detection point cleared: " + f.id);
                victim.discard();
                boat.discard();
                f.dolphin.discard();
                f.mob.discard();
            }
            helper.succeed();
        });
    }

    @GameTest(template = "basin", timeoutTicks = 100)
    public void ordinaryThrasherSwimsAway(GameTestHelper helper) { swimAway(helper, "thrasher"); }

    @GameTest(template = "basin", timeoutTicks = 100)
    public void greatThrasherSwimsAway(GameTestHelper helper) { swimAway(helper, "great_thrasher"); }

    private void swimAway(GameTestHelper helper, String id) {
        var f = fixture(helper, id);
        move(helper, f.mob, 14, 3, 14);
        move(helper, f.dolphin, 12, 3, 14);
        helper.runAfterDelay(3, () -> {
            f.mob.getRandom().setSeed(403L);
            f.mob.setNoAi(false);
            double initial = f.mob.distanceToSqr(f.dolphin);
            helper.runAfterDelay(50, () -> {
                System.out.println("[thrasher-retreat] " + id + " position=" + f.mob.position()
                        + " startD2=" + initial + " endD2=" + f.mob.distanceToSqr(f.dolphin)
                        + " repelled=" + ThrasherDolphinEvents.isRepelled(f.mob)
                        + " navigationDone=" + f.mob.getNavigation().isDone()
                        + " goals=" + f.mob.goalSelector.getAvailableGoals().stream().filter(g -> g.isRunning()).map(g -> g.getGoal().getClass().getSimpleName()).toList());
                helper.assertTrue(f.mob.distanceToSqr(f.dolphin) > initial + 4, "reachable water retreat increases separation: " + id);
                helper.assertTrue(f.mob.isInWater(), "escape stays submerged: " + id);
                helper.assertTrue(f.mob.getTarget() == null, "escape does not resume attacking: " + id);
                f.dolphin.discard();
                f.mob.discard();
                helper.succeed();
            });
        });
    }

    private Fixture fixture(GameTestHelper helper, String id) {
        var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("upgrade_aquatic", id));
        helper.assertTrue(type != EntityType.PIG, "load pinned Upgrade Aquatic for this rig");
        Mob mob = (Mob) type.create(helper.getLevel());
        helper.assertTrue(mob != null, "create " + id);
        move(helper, mob, 8, 3, 8);
        mob.setNoAi(true);
        helper.getLevel().addFreshEntity(mob);
        Dolphin dolphin = helper.spawn(EntityType.DOLPHIN, new BlockPos(25, 3, 8));
        dolphin.setNoAi(true);
        dolphin.setNoGravity(true);
        return new Fixture(id, mob, dolphin);
    }

    private static void move(GameTestHelper helper, net.minecraft.world.entity.Entity entity, double x, double y, double z) {
        Vec3 position = helper.absoluteVec(new Vec3(x, y, z));
        entity.moveTo(position.x, position.y, position.z);
    }

    private static void setDetectionPoint(GameTestHelper helper, Mob mob) {
        try {
            mob.getClass().getMethod("setPossibleDetectionPoint", Optional.class)
                    .invoke(mob, Optional.of(helper.absolutePos(new BlockPos(15, 3, 8))));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("pinned UA detection setter", e);
        }
    }

    private static Optional<?> detectionPoint(Mob mob) {
        try {
            return (Optional<?>) mob.getClass().getMethod("getPossibleDetectionPoint").invoke(mob);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("pinned UA detection getter", e);
        }
    }

    private record Fixture(String id, Mob mob, Dolphin dolphin) {}
}
