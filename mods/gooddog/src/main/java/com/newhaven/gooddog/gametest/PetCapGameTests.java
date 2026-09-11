package com.newhaven.gooddog.gametest;

import com.newhaven.gooddog.*;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;

@GameTestHolder("gooddog")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public class PetCapGameTests {
    private static Wolf dog(GameTestHelper h, ServerPlayer owner) {
        Wolf dog = h.spawn(EntityType.WOLF, new BlockPos(3, 1, 3));
        dog.setTame(true, true);
        dog.setOwnerUUID(owner.getUUID());
        PackRoster.registerOnTame(owner, dog);
        return dog;
    }

    private static void fill(GameTestHelper h, ServerPlayer owner) {
        for (int i = 0; i < GoodDogConfig.MAX_DOGS.get(); i++) dog(h, owner);
    }

    @GameTest(template = "gooddoggametests.arena")
    public void homecomingAtCapReturnsSamePetParkedAndPersistent(GameTestHelper h) {
        ServerPlayer owner = h.makeMockServerPlayerInLevel();
        fill(h, owner);
        Wolf away = dog(h, owner);
        away.setCustomName(Component.literal("Home again"));
        UUID id = away.getData(ModAttachments.DOG_ID).orElseThrow();
        owner.setRespawnPosition(h.getLevel().dimension(), h.absolutePos(new BlockPos(4, 1, 4)),
                0, true, false);
        PackRoster.markAway(owner, away, 0);
        var home = owner.getData(ModAttachments.DOG_ROSTER).byId(id).orElseThrow().home();
        away.discard();
        h.assertValueEqual(Homecoming.forceHome(owner), 1, "homecoming is allowed at cap");
        var slot = owner.getData(ModAttachments.DOG_ROSTER).byId(id).orElseThrow();
        var returned = (Wolf) h.getLevel().getEntity(slot.lastEntityUuid().orElseThrow());
        h.assertTrue(slot.isHome() && !slot.active() && returned.isOrderedToSit(), "return parks at cap");
        h.assertTrue(returned.isPersistenceRequired(), "returned pet is persistent");
        h.assertValueEqual(returned.getData(ModAttachments.DOG_ID).orElseThrow(), id, "stable pet identity");
        h.assertValueEqual(returned.getCustomName().getString(), "Home again", "name preserved");
        h.assertValueEqual(slot.home(), home, "home preserved");
        h.assertValueEqual((int) owner.getData(ModAttachments.DOG_ROSTER).countActive(),
                GoodDogConfig.MAX_DOGS.get(), "homecoming does not add a fourth active follower");
        h.succeed();
    }

    @GameTest(template = "gooddoggametests.arena")
    public void petDeathRunsHomeAndRespawnsAtBedLikeDogs(GameTestHelper h) {
        ServerPlayer owner = h.makeMockServerPlayerInLevel();
        TamableAnimal cat = h.spawn(EntityType.CAT, new BlockPos(3, 1, 3));
        cat.setTame(true, true);
        cat.setOwnerUUID(owner.getUUID());
        HomeMarkerInteractions.adoptPet(owner, cat);
        cat.setCustomName(Component.literal("Whiskers"));
        UUID id = cat.getData(ModAttachments.PET_ID).orElseThrow();
        owner.setRespawnPosition(h.getLevel().dimension(), h.absolutePos(new BlockPos(4, 1, 4)),
                0, true, false);

        // Fatal damage: the registered companion runs off instead of dying.
        cat.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(!cat.isAlive(), "companion entity removed on lethal hit");
        var awaySlot = owner.getData(ModAttachments.PET_ROSTER).byId(id).orElseThrow();
        h.assertTrue(awaySlot.isAway(), "slot flips AWAY instead of clearing");
        h.assertTrue(!awaySlot.active(), "an away companion is not an active follower");

        // Comes home at the owner's bed, weak, persistent, same identity and name.
        h.assertValueEqual(Homecoming.forceHome(owner), 1, "away companion is brought home");
        var homeSlot = owner.getData(ModAttachments.PET_ROSTER).byId(id).orElseThrow();
        h.assertTrue(homeSlot.isHome(), "returned slot is HOME");
        var returned = (TamableAnimal) h.getLevel().getEntity(homeSlot.entityUuid().orElseThrow());
        h.assertTrue(returned != null && returned.isPersistenceRequired(), "returned pet persists");
        h.assertValueEqual(returned.getData(ModAttachments.PET_ID).orElseThrow(), id,
                "stable companion identity across death");
        h.assertValueEqual(returned.getCustomName().getString(), "Whiskers", "name preserved");
        h.assertTrue(returned.getHealth() <= GoodDogConfig.REVIVE_HEALTH.get() + 1e-3,
                "returns frail like a dog");
        h.succeed();
    }

    @GameTest(template = "gooddoggametests.arena")
    public void nativeInteractionsPreserveUtilitiesAndCap(GameTestHelper h) {
        ServerPlayer owner = h.makeMockServerPlayerInLevel();
        fill(h, owner);
        Wolf wolf = dog(h, owner);
        TamableAnimal cat = h.spawn(EntityType.CAT, new BlockPos(4, 1, 4));
        cat.setTame(true, true);
        cat.setOwnerUUID(owner.getUUID());
        HomeMarkerInteractions.adoptPet(owner, cat);
        for (TamableAnimal pet : new TamableAnimal[]{wolf, cat}) {
            UUID entityId = pet.getUUID();
            for (InteractionHand hand : InteractionHand.values()) {
                owner.setItemInHand(hand, ItemStack.EMPTY);
                owner.interactOn(pet, hand);
                h.assertTrue(pet.isOrderedToSit(), "empty-hand activation at cap stays parked");
                owner.setItemInHand(hand, new ItemStack(Items.NAME_TAG));
                owner.interactOn(pet, hand);
                h.assertTrue(pet.isOrderedToSit(), "unnamed tag fallthrough cannot bypass cap");
                ItemStack tag = new ItemStack(Items.NAME_TAG);
                tag.set(DataComponents.CUSTOM_NAME, Component.literal("Cap test"));
                owner.setItemInHand(hand, tag);
                owner.interactOn(pet, hand);
                h.assertTrue(pet.hasCustomName(), "naming works while parked at cap");
                owner.setItemInHand(hand, new ItemStack(Items.LEAD));
                owner.interactOn(pet, hand);
                h.assertTrue(pet.isLeashed(), "leashing works at cap in either hand");
                pet.dropLeash(false, false);
                pet.setHealth(pet.getMaxHealth() - 2);
                owner.setItemInHand(hand, new ItemStack(pet == wolf ? Items.BEEF : Items.COD, 3));
                owner.interactOn(pet, hand);
                h.assertTrue(pet.getHealth() == pet.getMaxHealth(), "native feeding heals");
                pet.resetLove();
                pet.setAge(0);
                owner.interactOn(pet, hand);
                h.assertTrue(!pet.isInLove(),
                        "feed-no-breed: feeding a registered companion never starts love mode");
                h.assertTrue(pet.isOrderedToSit(), "feeding does not activate pet");
            }
            pet.setOrderedToSit(false);
            h.assertTrue(pet.isOrderedToSit(), "direct native setter cannot bypass cap");
            h.assertValueEqual(pet.getUUID(), entityId, "same entity retained");
        }
        ServerPlayer stranger = h.makeMockServerPlayerInLevel();
        stranger.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        stranger.interactOn(wolf, InteractionHand.MAIN_HAND);
        h.assertTrue(wolf.isOrderedToSit(), "non-owner cannot activate");
        h.assertValueEqual((int) owner.getData(ModAttachments.DOG_ROSTER).countActive()
                + owner.getData(ModAttachments.PET_ROSTER).countActive(), GoodDogConfig.MAX_DOGS.get(),
                "mixed roster remains capped");
        h.succeed();
    }

    @GameTest(template = "gooddoggametests.arena")
    public void nativeParkFreesSlotAndOffhandActivates(GameTestHelper h) {
        ServerPlayer owner = h.makeMockServerPlayerInLevel();
        Wolf first = dog(h, owner);
        for (int i = 1; i < GoodDogConfig.MAX_DOGS.get(); i++) dog(h, owner);
        Wolf parked = dog(h, owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        owner.interactOn(first, InteractionHand.MAIN_HAND);
        h.assertTrue(first.isOrderedToSit(), "native toggle parks");
        owner.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        owner.interactOn(parked, InteractionHand.OFF_HAND);
        h.assertTrue(!parked.isOrderedToSit(), "offhand activates when room exists");
        h.assertValueEqual((int) owner.getData(ModAttachments.DOG_ROSTER).countActive(),
                GoodDogConfig.MAX_DOGS.get(), "roster reflects actual transitions");
        h.succeed();
    }

    @GameTest(template = "gooddoggametests.arena")
    public void loadAndLoginReconcileWithoutPruningUnloadedPets(GameTestHelper h) {
        ServerPlayer owner = h.makeMockServerPlayerInLevel();
        fill(h, owner);
        Wolf extra = dog(h, owner);
        UUID id = extra.getData(ModAttachments.DOG_ID).orElseThrow();
        CompoundTag saved = new CompoundTag();
        extra.saveWithoutId(saved);
        saved.putBoolean("Sitting", false); // legacy standing entity, parked roster slot
        extra.discard();
        Wolf loaded = EntityType.WOLF.create(h.getLevel());
        loaded.load(saved);
        h.getLevel().addFreshEntity(loaded);
        h.assertTrue(loaded.isOrderedToSit(), "entity join forces over-cap load to sit");
        h.assertValueEqual(loaded.getData(ModAttachments.DOG_ID).orElseThrow(), id, "id persists");

        // Load while the owner is absent; then deliver the actual login event after owner returns.
        UUID unloadedId = UUID.randomUUID();
        PetSlot unloaded = PetSlot.fresh(unloadedId, "minecraft:cat", "Unloaded",
                UUID.randomUUID(), false);
        owner.setData(ModAttachments.PET_ROSTER, owner.getData(ModAttachments.PET_ROSTER).withSlot(unloaded));
        var connection = owner.connection.getConnection();
        owner.server.getPlayerList().remove(owner);
        loaded.discard();
        Wolf offlineLoad = EntityType.WOLF.create(h.getLevel());
        offlineLoad.load(saved);
        h.getLevel().addFreshEntity(offlineLoad);
        h.assertTrue(!offlineLoad.isOrderedToSit(), "offline load waits for roster");
        owner.server.getPlayerList().placeNewPlayer(connection, owner,
                net.minecraft.server.network.CommonListenerCookie.createInitial(owner.getGameProfile(), false));
        h.assertTrue(offlineLoad.isOrderedToSit(), "login reconciles previously loaded pet");
        h.assertTrue(!owner.getData(ModAttachments.DOG_ROSTER).byId(id).orElseThrow().active(),
                "slot remains parked");
        h.assertValueEqual(owner.getData(ModAttachments.PET_ROSTER).byId(unloadedId), Optional.of(unloaded),
                "unloaded slot preserved exactly");
        h.succeed();
    }

    @GameTest(template = "gooddoggametests.arena")
    public void loadedStateReconcilesBothRoomAndLegacyOverCap(GameTestHelper h) {
        ServerPlayer owner = h.makeMockServerPlayerInLevel();
        Wolf pet = dog(h, owner);
        UUID id = pet.getData(ModAttachments.DOG_ID).orElseThrow();
        pet.setOrderedToSit(true);
        CompoundTag saved = new CompoundTag();
        pet.saveWithoutId(saved);
        saved.putBoolean("Sitting", false);
        pet.discard();
        Wolf loaded = EntityType.WOLF.create(h.getLevel());
        loaded.load(saved);
        h.getLevel().addFreshEntity(loaded);
        h.assertTrue(!loaded.isOrderedToSit() && owner.getData(ModAttachments.DOG_ROSTER)
                .byId(id).orElseThrow().active(), "standing load activates when room exists");
        loaded.setOrderedToSit(true);
        fill(h, owner);
        // Legacy save says all four are active; even agreeing entity/slot flags need a cap check.
        var roster = owner.getData(ModAttachments.DOG_ROSTER);
        owner.setData(ModAttachments.DOG_ROSTER, roster.withSlot(roster.byId(id).orElseThrow().activated()));
        loaded.discard();
        Wolf legacy = EntityType.WOLF.create(h.getLevel());
        legacy.load(saved);
        h.getLevel().addFreshEntity(legacy);
        h.assertTrue(legacy.isOrderedToSit(), "legacy active fourth dog loads parked");
        h.assertValueEqual((int) owner.getData(ModAttachments.DOG_ROSTER).countActive(),
                GoodDogConfig.MAX_DOGS.get(), "legacy excess active slot reconciled");
        h.succeed();
    }
}
