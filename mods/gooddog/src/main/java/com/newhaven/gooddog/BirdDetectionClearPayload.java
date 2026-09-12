package com.newhaven.gooddog;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server → client: remove all bird-detection minimap markers placed by {@link BirdDetectionPayload}.
 * Sent when the bird is parked (sits down), recalled via whistle, or the detection scan finds no threats.
 */
public record BirdDetectionClearPayload() implements CustomPacketPayload {

    public static final Type<BirdDetectionClearPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(GoodDogMod.MOD_ID, "bird_detection_clear"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BirdDetectionClearPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public BirdDetectionClearPayload decode(RegistryFriendlyByteBuf buf) {
                    return new BirdDetectionClearPayload();
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, BirdDetectionClearPayload payload) {
                    // no fields
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
