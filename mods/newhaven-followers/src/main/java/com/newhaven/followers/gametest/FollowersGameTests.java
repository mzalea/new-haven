package com.newhaven.followers.gametest;

import com.newhaven.followers.Away;
import com.newhaven.followers.Follower;
import com.newhaven.followers.FollowerAttachments;
import com.newhaven.followers.Followers;
import com.newhaven.followers.FollowersConfig;
import com.newhaven.followers.Homecoming;
import com.newhaven.followers.Party;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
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

    private static List<UUID> party(ServerPlayer owner) {
        return owner.getData(FollowerAttachments.PARTY);
    }

    @GameTest(template = "arena")
    public void joinPerSpecies(GameTestHelper helper) {
        List<EntityType<? extends Mob>> species = List.of(
                EntityType.WOLF, EntityType.CAT, EntityType.PARROT, EntityType.HORSE);
        int x = 2;
        for (EntityType<? extends Mob> type : species) {
            ServerPlayer owner = helper.makeMockServerPlayerInLevel();
            Follower f = tamed(helper, owner, type, x++, 2);
            String key = EntityType.getKey(type).toString();
            helper.assertTrue(Party.join(owner, f) == Party.Join.JOINED, key + " joins the party");
            helper.assertTrue(party(owner).contains(f.mob().getUUID()), key + " is in the party list");
            helper.assertTrue(f.anchor().isEmpty(), key + " has no anchor while walking");
            helper.assertTrue(Party.join(owner, f) == Party.Join.ALREADY, key + " joins once");
        }
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void capSendsTheExtraToStay(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        int cap = FollowersConfig.MAX_PARTY.get();
        for (int i = 0; i < cap; i++) {
            helper.assertTrue(Party.join(owner, tamed(helper, owner, EntityType.WOLF, 2 + i, 3))
                    == Party.Join.JOINED, "dog " + i + " joins");
        }
        Follower extra = tamed(helper, owner, EntityType.CAT, 6, 6);
        helper.assertTrue(Party.join(owner, extra) == Party.Join.FULL, "the extra one is refused");
        Party.stay(owner, extra);
        helper.assertValueEqual(extra.anchor().orElseThrow().pos(), extra.mob().blockPosition(),
                "anchored where it stands");
        helper.assertValueEqual(party(owner).size(), cap, "party is at the cap");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void stayMakesRoom(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        int cap = FollowersConfig.MAX_PARTY.get();
        Follower first = tamed(helper, owner, EntityType.WOLF, 2, 4);
        Party.join(owner, first);
        for (int i = 1; i < cap; i++) {
            Party.join(owner, tamed(helper, owner, EntityType.WOLF, 2 + i, 4));
        }
        Follower extra = tamed(helper, owner, EntityType.HORSE, 6, 5);
        helper.assertTrue(Party.join(owner, extra) == Party.Join.FULL, "full party refuses a new member");
        Party.stay(owner, first);
        helper.assertTrue(!party(owner).contains(first.mob().getUUID()), "the member left the party");
        helper.assertTrue(first.anchor().isPresent(), "staying member is anchored");
        helper.assertTrue(Party.join(owner, extra) == Party.Join.JOINED, "now there is room");
        helper.assertValueEqual(party(owner).size(), cap, "party at cap again");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void runawayComesHomeSameEntity(GameTestHelper helper) {
        ServerPlayer wolfOwner = helper.makeMockServerPlayerInLevel();
        Follower wolfF = tamed(helper, wolfOwner, EntityType.WOLF, 2, 6);
        Wolf wolf = (Wolf) wolfF.mob();
        wolf.setVariant(helper.getLevel().registryAccess()
                .registryOrThrow(Registries.WOLF_VARIANT).getHolderOrThrow(WolfVariants.RUSTY));
        CompoundTag collar = wolf.saveWithoutId(new CompoundTag());
        collar.putByte("CollarColor", (byte) DyeColor.LIME.getId());
        wolf.load(collar);
        ServerPlayer catOwner = helper.makeMockServerPlayerInLevel();
        Follower catF = tamed(helper, catOwner, EntityType.CAT, 4, 6);
        Cat cat = (Cat) catF.mob();
        cat.setVariant(helper.getLevel().registryAccess()
                .registryOrThrow(Registries.CAT_VARIANT).getHolderOrThrow(CatVariant.JELLIE));
        ServerPlayer parrotOwner = helper.makeMockServerPlayerInLevel();
        Follower parrotF = tamed(helper, parrotOwner, EntityType.PARROT, 6, 6);
        Parrot parrot = (Parrot) parrotF.mob();
        parrot.setVariant(Parrot.Variant.BLUE);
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
        Away away = Away.get(helper.getLevel().getServer());
        for (Case c : cases) {
            Party.join(c.owner(), c.f());
            bedAt(helper, c.owner(), c.bedX(), c.bedZ());
            UUID entityUuid = c.f().mob().getUUID();
            String kind = EntityType.getKey(c.f().mob().getType()).toString();

            c.f().mob().kill();
            helper.assertTrue(c.f().mob().isRemoved(), kind + ": gone after fatal damage");
            helper.assertValueEqual(away.of(c.owner().getUUID()).size(), 1, kind + ": one away");

            helper.assertValueEqual(Homecoming.bringHome(c.owner(), true), 1, kind + ": one brought home");
            helper.assertTrue(away.of(c.owner().getUUID()).isEmpty(), kind + ": away list cleared");
            Entity back = helper.getLevel().getEntity(entityUuid);
            helper.assertTrue(back != null, kind + ": the same entity is back");
            Follower backF = Followers.owned(back).orElseThrow();
            helper.assertTrue(backF.isOwnedBy(c.owner()), kind + ": still owned");
            helper.assertTrue(!party(c.owner()).contains(entityUuid), kind + ": stays, out of the party");
            helper.assertValueEqual(backF.anchor().orElseThrow().pos(),
                    helper.absolutePos(new BlockPos(c.bedX(), 1, c.bedZ())), kind + ": anchored on the bed");
            helper.assertTrue(Math.abs(((Mob) back).getHealth() - 2.0f) < 0.01f, kind + ": at one heart");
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

    @GameTest(template = "arena", timeoutTicks = 400)
    public void stayFollowerReturnsToAnchor(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Follower f = tamed(helper, owner, EntityType.WOLF, 1, 1);
        Party.join(owner, f);
        Party.stay(owner, f);
        BlockPos anchor = f.anchor().orElseThrow().pos();
        int previous = FollowersConfig.STAY_RADIUS.get();
        FollowersConfig.STAY_RADIUS.set(3);
        BlockPos far = helper.absolutePos(new BlockPos(7, 1, 7));
        f.mob().teleportTo(far.getX() + 0.5, far.getY(), far.getZ() + 0.5);
        helper.assertTrue(f.mob().blockPosition().distSqr(anchor) > 9, "starts outside the radius");

        helper.succeedWhen(() -> {
            if (f.mob().blockPosition().distSqr(anchor) > 16) {
                throw new GameTestAssertException("not back yet");
            }
            FollowersConfig.STAY_RADIUS.set(previous);
        });
    }
}
