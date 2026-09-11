package com.newhaven.gooddog.gametest;

import com.newhaven.gooddog.AnticipatingFollowOwnerGoal;
import com.newhaven.gooddog.DogRoster;
import com.newhaven.gooddog.DogSlot;
import com.newhaven.gooddog.FollowBehavior;
import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.Homecoming;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.PackRoster;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * In-process integration tests for the runaway/homecoming pack, driving the real
 * {@link PackRoster}/{@link Homecoming} code against a live server level and a
 * mock owner. Run headless via {@code ./gradlew runGameTestServer}.
 */
@GameTestHolder("gooddog")
public class GooddogGameTests {

    private static Wolf tamed(GameTestHelper helper, ServerPlayer owner, int x, int z) {
        Wolf wolf = helper.spawn(EntityType.WOLF, new BlockPos(x, 1, z));
        wolf.setTame(true, true);
        wolf.setOwnerUUID(owner.getUUID());
        return wolf;
    }

    /** Dogs can always be tamed; a dog tamed while the active cap is full starts parked. */
    @GameTest(template = "arena")
    public void overCapTameStartsParked(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        int cap = GoodDogConfig.MAX_DOGS.get();
        for (int i = 0; i < cap; i++) {
            Wolf dog = tamed(helper, owner, 2 + i, 2);
            PackRoster.Register r = PackRoster.registerOnTame(owner, dog);
            helper.assertTrue(r == PackRoster.Register.REGISTERED,
                    "dog " + i + " should register as active while under cap");
        }
        // Cap is now full — taming a new dog registers it parked, not refused.
        Wolf extra = tamed(helper, owner, 2 + cap, 2);
        PackRoster.Register r = PackRoster.registerOnTame(owner, extra);
        helper.assertTrue(r == PackRoster.Register.REGISTERED_PARKED,
                "dog tamed while active cap is full must register as PARKED");
        DogRoster roster = owner.getData(ModAttachments.DOG_ROSTER);
        helper.assertValueEqual(roster.count(), cap + 1, "total roster grows past the cap");
        helper.assertValueEqual((int) roster.countActive(), cap, "active count stays at cap");
        helper.assertTrue(extra.isOrderedToSit(), "parked dog must be sitting");
        helper.succeed();
    }

    /** A downed dog goes AWAY (not gone) and keeps occupying its slot. */
    @GameTest(template = "arena")
    public void runawayKeepsTheSlot(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Wolf dog = tamed(helper, owner, 3, 3);
        PackRoster.registerOnTame(owner, dog);
        UUID dogId = dog.getData(ModAttachments.DOG_ID).orElseThrow();

        PackRoster.markAway(owner, dog, 1L);

        DogRoster roster = owner.getData(ModAttachments.DOG_ROSTER);
        helper.assertValueEqual(roster.count(), 1, "away dog still occupies its slot");
        helper.assertValueEqual((int) roster.awayCount(), 1, "one dog away");
        helper.assertTrue(roster.byId(dogId).orElseThrow().isAway(), "slot must be AWAY");
        helper.succeed();
    }

    /** An away dog whose morning has come re-spawns at its home at one heart. */
    @GameTest(template = "arena")
    public void comesHomeFrail(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Wolf dog = tamed(helper, owner, 4, 4);
        PackRoster.registerOnTame(owner, dog);
        UUID dogId = dog.getData(ModAttachments.DOG_ID).orElseThrow();
        // Home is the owner's bed: give the mock owner a respawn point in the arena.
        owner.setRespawnPosition(helper.getLevel().dimension(),
                helper.absolutePos(new BlockPos(4, 1, 4)), 0.0F, true, false);
        PackRoster.markAway(owner, dog, 0L); // due immediately
        dog.discard();                        // the original entity is gone

        int brought = Homecoming.forceHome(owner);
        helper.assertValueEqual(brought, 1, "one dog brought home");

        DogSlot slot = owner.getData(ModAttachments.DOG_ROSTER).byId(dogId).orElseThrow();
        helper.assertTrue(slot.isHome(), "slot is HOME again");
        Wolf revived = (Wolf) helper.getLevel().getEntity(slot.lastEntityUuid().orElseThrow());
        helper.assertTrue(revived != null, "a wolf spawned at home");
        helper.assertTrue(revived != null && Math.abs(revived.getHealth() - 2.0f) < 0.01f,
                "comes home at one heart (2 HP)");
        helper.assertTrue(revived != null && Math.abs(revived.getAttributeValue(Attributes.MOVEMENT_SPEED)
                - GoodDogConfig.FOLLOW_SPEED.get()) < 0.0001, "returned dog is tuned");
        helper.succeed();
    }

    /** Shears-dismiss frees the slot and untames the wolf. */
    @GameTest(template = "arena")
    public void dismissFreesSlotAndUntames(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Wolf dog = tamed(helper, owner, 5, 5);
        UUID entityId = dog.getUUID();
        PackRoster.registerOnTame(owner, dog);
        helper.assertValueEqual(owner.getData(ModAttachments.DOG_ROSTER).count(), 1, "one registered");

        PackRoster.dismissToWild(owner, dog);

        helper.assertTrue(!dog.isTame(), "dismissed dog is wild again");
        helper.assertValueEqual(dog.getUUID(), entityId, "same wolf entity preserved");
        helper.assertTrue(dog.getData(ModAttachments.DOG_ID).isEmpty(), "DOG_ID cleared");
        helper.assertValueEqual(owner.getData(ModAttachments.DOG_ROSTER).count(), 0, "slot freed");
        helper.assertValueEqual((float) dog.getAttributeValue(Attributes.MOVEMENT_SPEED), 0.3F,
                "vanilla speed restored");
        boolean hasVanilla = dog.goalSelector.getAvailableGoals().stream()
                .anyMatch(wrapped -> wrapped.getGoal().getClass() == FollowOwnerGoal.class);
        boolean hasAnticipating = dog.goalSelector.getAvailableGoals().stream()
                .anyMatch(wrapped -> wrapped.getGoal() instanceof AnticipatingFollowOwnerGoal);
        helper.assertTrue(hasVanilla, "vanilla follow goal restored");
        helper.assertTrue(!hasAnticipating, "anticipating follow goal removed");
        helper.succeed();
    }

    /** Registering tunes the dog's travel attributes and swaps in the anticipating follow goal. */
    @GameTest(template = "arena")
    public void registerTunesFollowBehavior(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Wolf dog = tamed(helper, owner, 6, 6);
        helper.assertValueEqual((float) dog.getAttributeBaseValue(Attributes.MOVEMENT_SPEED), 0.3F,
                "starts at vanilla wolf speed");
        FollowOwnerGoal originalVanilla = (FollowOwnerGoal) dog.goalSelector.getAvailableGoals().stream()
                .filter(wrapped -> wrapped.getPriority() == 6
                        && wrapped.getGoal().getClass() == FollowOwnerGoal.class)
                .findFirst()
                .orElseThrow()
                .getGoal();
        FollowOwnerGoal customFollow = new FollowOwnerGoal(dog, 1.0, 8.0F, 2.0F);
        dog.goalSelector.addGoal(11, customFollow);

        helper.assertTrue(PackRoster.registerOnTame(owner, dog) == PackRoster.Register.REGISTERED,
                "dog registers");
        helper.assertValueEqual((float) dog.getAttributeValue(Attributes.MOVEMENT_SPEED),
                GoodDogConfig.FOLLOW_SPEED.get().floatValue(), "speed tuned");
        helper.assertValueEqual((float) dog.getAttributeValue(Attributes.FOLLOW_RANGE),
                GoodDogConfig.FOLLOW_RANGE.get().floatValue(), "follow range tuned");
        helper.assertValueEqual((float) dog.getAttributeValue(Attributes.STEP_HEIGHT),
                GoodDogConfig.STEP_HEIGHT.get().floatValue(), "step height tuned");

        boolean hasAnticipating = false;
        boolean hasVanillaSlot = false;
        for (WrappedGoal wrapped : dog.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof AnticipatingFollowOwnerGoal) {
                hasAnticipating = true;
            }
            if (wrapped.getPriority() == 6 && wrapped.getGoal().getClass() == FollowOwnerGoal.class) {
                hasVanillaSlot = true;
            }
        }
        helper.assertTrue(hasAnticipating, "anticipating follow goal installed");
        helper.assertTrue(!hasVanillaSlot, "vanilla follow goal removed");
        helper.assertTrue(dog.goalSelector.getAvailableGoals().stream()
                .anyMatch(wrapped -> wrapped.getGoal() == customFollow),
                "custom follow goal preserved");

        FollowBehavior.tune(dog); // idempotent — a second pass adds no duplicate
        int follows = 0;
        for (WrappedGoal wrapped : dog.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof AnticipatingFollowOwnerGoal) {
                follows++;
            }
        }
        helper.assertValueEqual(follows, 1, "no duplicate follow goal");

        FollowBehavior.restore(dog);
        helper.assertTrue(dog.goalSelector.getAvailableGoals().stream()
                .anyMatch(wrapped -> wrapped.getPriority() == 6
                        && wrapped.getGoal() == originalVanilla),
                "original vanilla follow goal restored");
        helper.assertTrue(dog.goalSelector.getAvailableGoals().stream()
                .anyMatch(wrapped -> wrapped.getGoal() == customFollow),
                "custom follow goal still preserved after restore");
        helper.succeed();
    }

    /** An ambiguous vanilla-priority slot is left untouched rather than removing another mod's goal. */
    @GameTest(template = "arena")
    public void duplicateVanillaFollowSlotIsPreserved(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Wolf dog = tamed(helper, owner, 7, 7);
        FollowOwnerGoal additionalFollow = new FollowOwnerGoal(dog, 1.0, 8.0F, 2.0F);
        dog.goalSelector.addGoal(6, additionalFollow);

        FollowBehavior.tune(dog);

        long vanillaGoals = dog.goalSelector.getAvailableGoals().stream()
                .filter(wrapped -> wrapped.getPriority() == 6
                        && wrapped.getGoal().getClass() == FollowOwnerGoal.class)
                .count();
        helper.assertValueEqual(vanillaGoals, 2L, "both vanilla-priority follow goals preserved");
        helper.assertTrue(dog.goalSelector.getAvailableGoals().stream()
                .noneMatch(wrapped -> wrapped.getGoal() instanceof AnticipatingFollowOwnerGoal),
                "ambiguous follow slot is not replaced");
        helper.succeed();
    }
}
