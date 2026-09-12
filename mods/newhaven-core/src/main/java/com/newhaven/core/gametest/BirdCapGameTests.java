package com.newhaven.core.gametest;

import com.newhaven.core.BirdScoutRegistry;
import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.PackRoster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("newhaven_bird_cap")
@PrefixGameTestTemplate(false)
public class BirdCapGameTests {
    @GameTest(template = "arena")
    public void nativeBirdWhistleParksAndCapsEveryActivation(GameTestHelper h) {
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "bird-cap-test"), false);
        var owner = new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                cookie.gameProfile(), cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        owner.server.getPlayerList().placeNewPlayer(connection, owner, cookie);
        var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("naturalist:bird"));
        h.assertTrue(type != EntityType.PIG, "run with -PnaturalistTestJar=<pinned jar>");
        var bird = (TamableAnimal) h.spawn(type, new BlockPos(4, 1, 4));
        bird.setTame(true, true);
        bird.setOwnerUUID(owner.getUUID());
        var whistle = BuiltInRegistries.ITEM.get(ResourceLocation.parse("gooddog:pet_whistle"));
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(whistle));
        owner.interactOn(bird, InteractionHand.MAIN_HAND);
        var id = bird.getData(ModAttachments.PET_ID).orElseThrow();
        h.assertTrue(!bird.isOrderedToSit(), "first whistle adopts active bird");
        bird.startRiding(owner, true);
        owner.interactOn(bird, InteractionHand.MAIN_HAND);
        h.assertTrue(bird.isOrderedToSit() && !bird.isPassenger(), "recall dismounts and parks");
        h.assertTrue(BirdScoutRegistry.activeOwner(bird.getUUID(), bird.level().getGameTime()) == null,
                "recall clears old scout deployment");
        h.assertTrue(!owner.getData(ModAttachments.PET_ROSTER).byId(id).orElseThrow().active(),
                "recall frees the active slot");
        owner.moveTo(bird.position());
        owner.server.getCommands().performPrefixedCommand(owner.createCommandSourceStack().withPermission(2), "scout");
        h.assertTrue(!bird.isOrderedToSit(), "admin call activates with room");
        owner.server.getCommands().performPrefixedCommand(owner.createCommandSourceStack().withPermission(2), "scout recall");
        h.assertTrue(bird.isOrderedToSit(), "admin recall parks too");
        for (int i = 0; i < GoodDogConfig.MAX_DOGS.get(); i++) {
            var wolf = h.spawn(EntityType.WOLF, new BlockPos(3, 1, 3));
            wolf.setTame(true, true);
            wolf.setOwnerUUID(owner.getUUID());
            PackRoster.registerOnTame(owner, wolf);
        }
        owner.interactOn(bird, InteractionHand.MAIN_HAND);
        h.assertTrue(bird.isOrderedToSit(), "pet whistle cannot exceed cap");
        owner.server.getCommands().performPrefixedCommand(owner.createCommandSourceStack().withPermission(2), "scout");
        h.assertTrue(bird.isOrderedToSit(), "admin call cannot bypass cap");
        bird.setOnGround(true);
        owner.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        owner.interactOn(bird, InteractionHand.OFF_HAND);
        h.assertTrue(bird.isOrderedToSit(), "native bird offhand sit toggle cannot exceed cap");
        owner.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("naturalist:whistle"))));
        owner.interactOn(bird, InteractionHand.MAIN_HAND);
        h.assertTrue(bird.isOrderedToSit(), "Naturalist's own whistle cannot exceed cap");
        bird.setHealth(bird.getMaxHealth() - 1);
        owner.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.WHEAT_SEEDS));
        owner.interactOn(bird, InteractionHand.OFF_HAND);
        h.assertTrue(bird.getHealth() == bird.getMaxHealth(), "native bird feeding preserved");
        h.assertValueEqual(bird.getData(ModAttachments.PET_ID).orElseThrow(), id, "same pet persists");
        h.succeed();
    }
}
