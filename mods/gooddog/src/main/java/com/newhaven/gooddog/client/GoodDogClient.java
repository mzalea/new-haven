package com.newhaven.gooddog.client;

import com.newhaven.gooddog.network.OpenTrainingPayload;
import net.minecraft.client.Minecraft;

/**
 * Client-only entry point for training-screen packets. Referenced solely from
 * a lazily-invoked lambda in the common network class, so it (and the client
 * classes it touches) never load on a dedicated server.
 */
public final class GoodDogClient {

    /** Open the training screen, or refresh it if it's already up for this dog. */
    public static void openTraining(OpenTrainingPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TrainingScreen screen && screen.entityId() == payload.entityId()) {
            screen.refresh(payload);
        } else {
            mc.setScreen(new TrainingScreen(payload));
        }
    }

    private GoodDogClient() {}
}
