package com.newhaven.gooddog.gametest;

import com.newhaven.gooddog.DogRoster;
import com.newhaven.gooddog.DogSlot;
import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.Homecoming;
import com.newhaven.gooddog.ModAttachments;
import net.minecraft.network.chat.Component;
import com.newhaven.gooddog.PackRoster;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.WolfVariants;
import net.minecraft.world.item.DyeColor;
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

    /** Taming registers dogs up to the cap; an over-cap tame is refused. */
    @GameTest(template = "arena")
    public void capBlocksOverTheLimit(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        int cap = GoodDogConfig.MAX_DOGS.get();
        for (int i = 0; i < cap; i++) {
            Wolf dog = tamed(helper, owner, 2 + i, 2);
            helper.assertTrue(PackRoster.registerOnTame(owner, dog) == PackRoster.Register.REGISTERED,
                    "dog " + i + " should register");
        }
        Wolf overflow = tamed(helper, owner, 2 + cap, 2);
        helper.assertTrue(PackRoster.registerOnTame(owner, overflow) == PackRoster.Register.PACK_FULL,
                "the over-cap dog must be refused");
        helper.assertValueEqual(owner.getData(ModAttachments.DOG_ROSTER).count(), cap,
                "roster count equals the cap");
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
        helper.succeed();
    }

    /** The dog that comes home is the same wolf: same UUID, coat, and collar. */
    @GameTest(template = "arena")
    public void comesHomeAsTheSameWolf(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Wolf dog = tamed(helper, owner, 6, 6);
        dog.setVariant(helper.getLevel().registryAccess()
                .registryOrThrow(Registries.WOLF_VARIANT).getHolderOrThrow(WolfVariants.RUSTY));
        CompoundTag collar = dog.saveWithoutId(new CompoundTag());
        collar.putByte("CollarColor", (byte) DyeColor.LIME.getId());
        dog.load(collar);
        PackRoster.registerOnTame(owner, dog);
        UUID dogId = dog.getData(ModAttachments.DOG_ID).orElseThrow();
        UUID entityUuid = dog.getUUID();
        owner.setRespawnPosition(helper.getLevel().dimension(),
                helper.absolutePos(new BlockPos(6, 1, 6)), 0.0F, true, false);
        PackRoster.markAway(owner, dog, 0L);
        dog.discard();

        helper.assertValueEqual(Homecoming.forceHome(owner), 1, "one dog brought home");

        DogSlot slot = owner.getData(ModAttachments.DOG_ROSTER).byId(dogId).orElseThrow();
        helper.assertValueEqual(slot.lastEntityUuid().orElseThrow(), entityUuid, "same entity UUID");
        Wolf back = (Wolf) helper.getLevel().getEntity(entityUuid);
        helper.assertTrue(back != null, "the wolf is back in the level");
        helper.assertTrue(back != null && back.getVariant().is(WolfVariants.RUSTY), "same coat");
        helper.assertTrue(back != null && back.getCollarColor() == DyeColor.LIME, "same collar");
        helper.assertTrue(back != null && back.isTame() && owner.getUUID().equals(back.getOwnerUUID()),
                "still owned");
        helper.assertTrue(slot.body().isEmpty(), "snapshot cleared once home");
        helper.assertTrue(back != null && back.isOrderedToSit(), "waits sitting at the bed");
        helper.succeed();
    }

    /** A dog deleted outright (not a runaway) is recovered from the archive as the same wolf. */
    @GameTest(template = "arena")
    public void recoverBringsBackALostDog(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Wolf dog = tamed(helper, owner, 7, 7);
        dog.setCustomName(Component.literal("Biscuit"));
        dog.setVariant(helper.getLevel().registryAccess()
                .registryOrThrow(Registries.WOLF_VARIANT).getHolderOrThrow(WolfVariants.SPOTTED));
        PackRoster.registerOnTame(owner, dog);
        UUID entityUuid = dog.getUUID();
        owner.setRespawnPosition(helper.getLevel().dimension(),
                helper.absolutePos(new BlockPos(7, 1, 7)), 0.0F, true, false);

        helper.assertTrue(PackRoster.recover(owner, "biscuit") == PackRoster.Recover.STILL_LOADED,
                "a loaded dog is not lost");
        dog.discard(); // lost without a runaway: no death, slot still HOME

        helper.assertTrue(PackRoster.recover(owner, "biscuit") == PackRoster.Recover.STARTED,
                "recover starts for a lost dog");
        Wolf back = (Wolf) helper.getLevel().getEntity(entityUuid);
        helper.assertTrue(back != null, "the same wolf is back");
        helper.assertTrue(back != null && back.getVariant().is(WolfVariants.SPOTTED), "same coat");
        helper.assertTrue(PackRoster.recover(owner, "nobody") == PackRoster.Recover.NO_SUCH_DOG,
                "unknown name refused");
        helper.succeed();
    }

    /** Shears-dismiss frees the slot and untames the wolf. */
    @GameTest(template = "arena")
    public void dismissFreesSlotAndUntames(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Wolf dog = tamed(helper, owner, 5, 5);
        PackRoster.registerOnTame(owner, dog);
        helper.assertValueEqual(owner.getData(ModAttachments.DOG_ROSTER).count(), 1, "one registered");

        PackRoster.dismissToWild(owner, dog);

        helper.assertTrue(!dog.isTame(), "dismissed dog is wild again");
        helper.assertTrue(dog.getData(ModAttachments.DOG_ID).isEmpty(), "DOG_ID cleared");
        helper.assertValueEqual(owner.getData(ModAttachments.DOG_ROSTER).count(), 0, "slot freed");
        helper.succeed();
    }
}
