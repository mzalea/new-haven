package com.newhaven.followers.gametest;

import com.newhaven.followers.Follower;
import com.newhaven.followers.FollowerAttachments;
import com.newhaven.followers.FollowerLink;
import com.newhaven.followers.FollowerMode;
import com.newhaven.followers.FollowerRoster;
import com.newhaven.followers.FollowerSlot;
import com.newhaven.followers.FollowerStatus;
import com.newhaven.followers.Followers;
import com.newhaven.followers.FollowersConfig;
import com.newhaven.followers.Homecoming;
import com.newhaven.followers.LegacyGoodDog;
import com.newhaven.followers.Roster;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.WolfVariants;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Markings;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * In-process integration tests driving the real {@link Roster}/{@link Homecoming}
 * code against a live server level and mock owners, for every species vanilla
 * ships (the hedgehog needs Naturalist, absent here). Run headless via
 * {@code ./gradlew runGameTestServer}.
 */
@GameTestHolder("newhaven_followers")
public class FollowersGameTests {

    private static <T extends Mob> Follower tamed(GameTestHelper helper, ServerPlayer owner,
                                                   EntityType<T> type, int x, int z) {
        T mob = helper.spawn(type, new BlockPos(x, 1, z));
        Follower f = Followers.of(mob).orElseThrow();
        f.setOwner(owner.getUUID());
        return f;
    }

    private static void bedAt(GameTestHelper helper, ServerPlayer owner, int x, int z) {
        owner.setRespawnPosition(helper.getLevel().dimension(),
                helper.absolutePos(new BlockPos(x, 1, z)), 0.0F, true, false);
    }

    private static FollowerSlot slotOf(ServerPlayer owner, Follower f) {
        return owner.getData(FollowerAttachments.ROSTER)
                .byId(f.link().orElseThrow().followerId()).orElseThrow();
    }

    /** Each vanilla species registers, links, records its type and joins the party. */
    @GameTest(template = "arena")
    public void registerJoinsPartyPerSpecies(GameTestHelper helper) {
        List<EntityType<? extends Mob>> species = List.of(
                EntityType.WOLF, EntityType.CAT, EntityType.PARROT, EntityType.HORSE);
        int x = 2;
        for (EntityType<? extends Mob> type : species) {
            ServerPlayer owner = helper.makeMockServerPlayerInLevel();
            Follower f = tamed(helper, owner, type, x++, 2);
            String key = EntityType.getKey(type).toString();
            helper.assertTrue(Roster.register(owner, f) == Roster.Register.JOINED_PARTY, key + " joins the party");
            helper.assertTrue(f.link().isPresent(), key + " is linked");
            FollowerSlot slot = slotOf(owner, f);
            helper.assertValueEqual(slot.entityType(), key, key + " slot records its type");
            helper.assertTrue(slot.inParty(), key + " slot is in the party");
            helper.assertTrue(Roster.register(owner, f) == Roster.Register.ALREADY, key + " registers once");
        }
        helper.succeed();
    }

    /** Taming past the cap is never refused: the extra follower stays where it stands. */
    @GameTest(template = "arena")
    public void capSendsTheExtraToStay(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        int cap = FollowersConfig.MAX_PARTY.get();
        for (int i = 0; i < cap; i++) {
            helper.assertTrue(Roster.register(owner, tamed(helper, owner, EntityType.WOLF, 2 + i, 3))
                    == Roster.Register.JOINED_PARTY, "dog " + i + " joins");
        }
        Follower extra = tamed(helper, owner, EntityType.CAT, 6, 6);
        helper.assertTrue(Roster.register(owner, extra) == Roster.Register.STAYING, "the extra one stays");
        FollowerSlot slot = slotOf(owner, extra);
        helper.assertTrue(slot.mode() == FollowerMode.STAY, "slot mode is STAY");
        helper.assertValueEqual(slot.anchor().orElseThrow().pos(), extra.mob().blockPosition(),
                "anchored where it stands");
        FollowerRoster roster = owner.getData(FollowerAttachments.ROSTER);
        helper.assertValueEqual(roster.partyCount(), cap, "party is at the cap");
        helper.assertValueEqual(roster.count(), cap + 1, "but the extra is still owned");
        helper.succeed();
    }

    /** Joining the party is cap-gated; telling one to stay makes room. */
    @GameTest(template = "arena")
    public void modeToggleRespectsCap(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        int cap = FollowersConfig.MAX_PARTY.get();
        Follower first = tamed(helper, owner, EntityType.WOLF, 2, 4);
        Roster.register(owner, first);
        for (int i = 1; i < cap; i++) {
            Roster.register(owner, tamed(helper, owner, EntityType.WOLF, 2 + i, 4));
        }
        Follower extra = tamed(helper, owner, EntityType.HORSE, 6, 5);
        Roster.register(owner, extra);

        helper.assertTrue(Roster.setMode(owner, extra, FollowerMode.PARTY) == Roster.Mode.PARTY_FULL,
                "full party refuses a new member");
        helper.assertTrue(Roster.setMode(owner, first, FollowerMode.STAY) == Roster.Mode.STAY,
                "a member can be told to stay");
        helper.assertTrue(slotOf(owner, first).anchor().isPresent(), "staying member is anchored");
        helper.assertTrue(Roster.setMode(owner, extra, FollowerMode.PARTY) == Roster.Mode.PARTY,
                "now there is room");
        helper.assertTrue(extra.link().orElseThrow().mode() == FollowerMode.PARTY, "link follows the slot");
        helper.assertValueEqual(owner.getData(FollowerAttachments.ROSTER).partyCount(), cap, "party at cap again");
        helper.succeed();
    }

    /** A runaway comes home as the same entity, every species: same UUID, look and owner. */
    @GameTest(template = "arena")
    public void runawayComesHomeSameEntity(GameTestHelper helper) {
        // Wolf with a coat and collar.
        ServerPlayer wolfOwner = helper.makeMockServerPlayerInLevel();
        Follower wolfF = tamed(helper, wolfOwner, EntityType.WOLF, 2, 6);
        Wolf wolf = (Wolf) wolfF.mob();
        wolf.setVariant(helper.getLevel().registryAccess()
                .registryOrThrow(Registries.WOLF_VARIANT).getHolderOrThrow(WolfVariants.RUSTY));
        CompoundTag collar = wolf.saveWithoutId(new CompoundTag());
        collar.putByte("CollarColor", (byte) DyeColor.LIME.getId());
        wolf.load(collar);
        // Cat with a variant.
        ServerPlayer catOwner = helper.makeMockServerPlayerInLevel();
        Follower catF = tamed(helper, catOwner, EntityType.CAT, 4, 6);
        Cat cat = (Cat) catF.mob();
        cat.setVariant(helper.getLevel().registryAccess()
                .registryOrThrow(Registries.CAT_VARIANT).getHolderOrThrow(CatVariant.JELLIE));
        // Parrot with a variant.
        ServerPlayer parrotOwner = helper.makeMockServerPlayerInLevel();
        Follower parrotF = tamed(helper, parrotOwner, EntityType.PARROT, 6, 6);
        Parrot parrot = (Parrot) parrotF.mob();
        parrot.setVariant(Parrot.Variant.BLUE);
        // Horse with a coat.
        ServerPlayer horseOwner = helper.makeMockServerPlayerInLevel();
        Follower horseF = tamed(helper, horseOwner, EntityType.HORSE, 2, 2);
        Horse horse = (Horse) horseF.mob();
        CompoundTag coat = horse.saveWithoutId(new CompoundTag());
        coat.putInt("Variant", Variant.BLACK.getId() | (Markings.WHITE_DOTS.getId() << 8));
        horse.load(coat);

        record Case(ServerPlayer owner, Follower f, int bedX, int bedZ) {}
        List<Case> cases = List.of(
                new Case(wolfOwner, wolfF, 2, 7), new Case(catOwner, catF, 4, 7),
                new Case(parrotOwner, parrotF, 6, 7), new Case(horseOwner, horseF, 7, 2));
        for (Case c : cases) {
            Roster.register(c.owner(), c.f());
            bedAt(helper, c.owner(), c.bedX(), c.bedZ());
            UUID entityUuid = c.f().mob().getUUID();
            String kind = EntityType.getKey(c.f().mob().getType()).toString();
            Roster.markAway(c.owner(), c.f(), 0L);
            c.f().mob().discard();

            helper.assertValueEqual(Homecoming.forceHome(c.owner()), 1, kind + ": one brought home");
            FollowerSlot slot = c.owner().getData(FollowerAttachments.ROSTER).slots().get(0);
            helper.assertTrue(slot.isHome(), kind + ": HOME again");
            helper.assertTrue(slot.mode() == FollowerMode.STAY, kind + ": stays at the bed");
            helper.assertValueEqual(slot.anchor().orElseThrow().pos(),
                    helper.absolutePos(new BlockPos(c.bedX(), 1, c.bedZ())), kind + ": anchored on the bed");
            helper.assertTrue(slot.body().isEmpty(), kind + ": snapshot cleared once home");
            Entity back = helper.getLevel().getEntity(entityUuid);
            helper.assertTrue(back != null, kind + ": the same entity is back");
            Follower backF = Followers.linked(back).orElseThrow();
            helper.assertTrue(backF.isOwnedBy(c.owner()), kind + ": still owned");
            helper.assertTrue(Math.abs(((Mob) back).getHealth() - 2.0f) < 0.01f, kind + ": at one heart");
            helper.assertTrue(backF.link().orElseThrow().mode() == FollowerMode.STAY, kind + ": link says STAY");
        }
        Wolf wolfBack = (Wolf) helper.getLevel().getEntity(wolf.getUUID());
        helper.assertTrue(wolfBack.getVariant().is(WolfVariants.RUSTY), "wolf: same coat");
        helper.assertTrue(wolfBack.getCollarColor() == DyeColor.LIME, "wolf: same collar");
        helper.assertTrue(wolfBack.isOrderedToSit(), "wolf: sitting at the bed");
        Cat catBack = (Cat) helper.getLevel().getEntity(cat.getUUID());
        helper.assertTrue(catBack.getVariant().is(CatVariant.JELLIE), "cat: same variant");
        Parrot parrotBack = (Parrot) helper.getLevel().getEntity(parrot.getUUID());
        helper.assertTrue(parrotBack.getVariant() == Parrot.Variant.BLUE, "parrot: same variant");
        Horse horseBack = (Horse) helper.getLevel().getEntity(horse.getUUID());
        helper.assertTrue(horseBack.getVariant() == Variant.BLACK, "horse: same coat");
        helper.assertTrue(horseBack.getMarkings() == Markings.WHITE_DOTS, "horse: same markings");
        helper.assertTrue(horseBack.isTamed(), "horse: still tamed");
        helper.succeed();
    }

    /** A follower deleted outright (not a runaway) is recovered from the archive as the same animal. */
    @GameTest(template = "arena")
    public void recoverBringsBackALostFollower(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Follower f = tamed(helper, owner, EntityType.CAT, 5, 5);
        Cat cat = (Cat) f.mob();
        cat.setCustomName(Component.literal("Biscuit"));
        cat.setVariant(helper.getLevel().registryAccess()
                .registryOrThrow(Registries.CAT_VARIANT).getHolderOrThrow(CatVariant.RAGDOLL));
        Roster.register(owner, f);
        UUID entityUuid = cat.getUUID();
        bedAt(helper, owner, 5, 6);

        helper.assertTrue(Roster.recover(owner, "biscuit") == Roster.Recover.STILL_LOADED, "a loaded one is not lost");
        cat.discard(); // lost without a runaway: no death, slot still HOME (the archive copy came from onLeave)

        helper.assertTrue(Roster.recover(owner, "biscuit") == Roster.Recover.STARTED, "recover starts");
        Cat back = (Cat) helper.getLevel().getEntity(entityUuid);
        helper.assertTrue(back != null, "the same cat is back");
        helper.assertTrue(back != null && back.getVariant().is(CatVariant.RAGDOLL), "same variant");
        helper.assertTrue(Roster.recover(owner, "nobody") == Roster.Recover.NO_SUCH_FOLLOWER, "unknown name refused");
        helper.succeed();
    }

    /** Dismissing frees the slot and untames the animal, for a tamable and a horse. */
    @GameTest(template = "arena")
    public void dismissFreesSlotAndUntames(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Follower wolf = tamed(helper, owner, EntityType.WOLF, 3, 3);
        Follower horse = tamed(helper, owner, EntityType.HORSE, 6, 3);
        Roster.register(owner, wolf);
        Roster.register(owner, horse);
        helper.assertValueEqual(owner.getData(FollowerAttachments.ROSTER).count(), 2, "two registered");

        Roster.dismissToWild(owner, wolf);
        Roster.dismissToWild(owner, horse);

        for (Follower f : List.of(wolf, horse)) {
            String kind = EntityType.getKey(f.mob().getType()).toString();
            helper.assertTrue(!f.isTamed(), kind + ": wild again");
            helper.assertTrue(f.ownerUuid().isEmpty(), kind + ": no owner");
            helper.assertTrue(f.link().isEmpty(), kind + ": link cleared");
        }
        helper.assertValueEqual(owner.getData(FollowerAttachments.ROSTER).count(), 0, "slots freed");
        helper.succeed();
    }

    /** A gooddog roster and dog back-pointer convert into follower slots and links, then vanish. */
    @GameTest(template = "arena")
    public void legacyRosterMigratesOnLogin(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Wolf wolf = helper.spawn(EntityType.WOLF, new BlockPos(4, 1, 4));
        wolf.setTame(true, true);
        wolf.setOwnerUUID(owner.getUUID());
        UUID dogId = UUID.randomUUID();
        GlobalPos home = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(4, 1, 4)));
        owner.setData(LegacyGoodDog.ROSTER.get(), List.of(new LegacyGoodDog.LegacyDogSlot(
                dogId, "Rex", Optional.of(home), FollowerStatus.HOME, Optional.of(wolf.getUUID()), -1L, Optional.empty())));
        wolf.setData(LegacyGoodDog.DOG_ID.get(), Optional.of(dogId));

        helper.assertValueEqual(LegacyGoodDog.migrate(owner), 1, "one dog migrated");
        LegacyGoodDog.migrate(wolf);

        FollowerSlot slot = owner.getData(FollowerAttachments.ROSTER).byId(dogId).orElseThrow();
        helper.assertValueEqual(slot.entityType(), "minecraft:wolf", "a wolf");
        helper.assertValueEqual(slot.name(), "Rex", "name kept");
        helper.assertTrue(slot.inParty(), "a home dog joins the party");
        helper.assertTrue(!owner.hasData(LegacyGoodDog.ROSTER.get()), "old roster removed");
        FollowerLink link = wolf.getData(FollowerAttachments.LINK).orElseThrow();
        helper.assertValueEqual(link.followerId(), dogId, "wolf linked to its slot");
        helper.assertTrue(!wolf.hasData(LegacyGoodDog.DOG_ID.get()), "old dog_id removed");
        helper.assertValueEqual(LegacyGoodDog.migrate(owner), 0, "second run is a no-op");
        helper.succeed();
    }

    /** A staying follower that drifts past the stay radius walks back to its anchor. */
    @GameTest(template = "arena", timeoutTicks = 400)
    public void stayFollowerReturnsToAnchor(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Follower f = tamed(helper, owner, EntityType.WOLF, 1, 1);
        Roster.register(owner, f);
        helper.assertTrue(Roster.setMode(owner, f, FollowerMode.STAY) == Roster.Mode.STAY, "told to stay");
        BlockPos anchor = f.link().orElseThrow().anchor().orElseThrow().pos();
        int previous = FollowersConfig.STAY_RADIUS.get();
        FollowersConfig.STAY_RADIUS.set(3);
        BlockPos far = helper.absolutePos(new BlockPos(7, 1, 7));
        f.mob().teleportTo(far.getX() + 0.5, far.getY(), far.getZ() + 0.5);
        helper.assertTrue(f.mob().blockPosition().distSqr(anchor) > 9, "starts outside the radius");

        helper.succeedWhen(() -> {
            if (f.mob().blockPosition().distSqr(anchor) > 16) {
                throw new net.minecraft.gametest.framework.GameTestAssertException("not back yet");
            }
            FollowersConfig.STAY_RADIUS.set(previous);
        });
    }
}
