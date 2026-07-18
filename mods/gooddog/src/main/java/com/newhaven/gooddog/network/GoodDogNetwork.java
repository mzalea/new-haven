package com.newhaven.gooddog.network;

import com.newhaven.gooddog.DogTraining;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.client.GoodDogClient;
import com.newhaven.gooddog.skills.Skill;
import com.newhaven.gooddog.skills.SkillTree;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers the training-screen payloads and handles the server-bound one. */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class GoodDogNetwork {

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        // The client handler is reached via a lambda that *calls* a client-only
        // class rather than a method reference to it, so a dedicated server
        // (which never invokes this handler) never links client classes.
        registrar.playToClient(OpenTrainingPayload.TYPE, OpenTrainingPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> GoodDogClient.openTraining(payload)));
        registrar.playToServer(SpendPointPayload.TYPE, SpendPointPayload.STREAM_CODEC,
                GoodDogNetwork::handleSpend);
    }

    private static void handleSpend(SpendPointPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }
            Entity target = player.level().getEntity(payload.entityId());
            if (target instanceof Wolf dog && dog.isTame() && dog.isOwnedBy(player)) {
                SkillTree.tryUnlock(dog, payload.skillId());
                // Refresh the still-open screen with the authoritative new state.
                PacketDistributor.sendToPlayer(player, snapshot(dog));
            }
        });
    }

    /** Build the screen snapshot payload from a dog's current training data. */
    public static OpenTrainingPayload snapshot(Wolf dog) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        return new OpenTrainingPayload(dog.getId(), t.xp(), t.level(), t.unspentPoints(),
                List.copyOf(t.unlockedSkills()),
                t.career().map(Skill.Line::key).orElse(OpenTrainingPayload.NO_CAREER));
    }

    private GoodDogNetwork() {}
}
