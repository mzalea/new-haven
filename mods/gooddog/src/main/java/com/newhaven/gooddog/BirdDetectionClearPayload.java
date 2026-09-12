package com.newhaven.gooddog;

import java.util.UUID;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server → client: remove only this bird's detection in this dimension.
 * Sent when the bird is parked (sits down), recalled via whistle, or the detection scan finds no threats.
 */
public record BirdDetectionClearPayload(UUID birdId, ResourceLocation dimension) implements CustomPacketPayload {

    public static final Type<BirdDetectionClearPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(GoodDogMod.MOD_ID, "bird_detection_clear"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BirdDetectionClearPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public BirdDetectionClearPayload decode(RegistryFriendlyByteBuf buf) {
                    return new BirdDetectionClearPayload(buf.readUUID(), buf.readResourceLocation());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, BirdDetectionClearPayload payload) {
                    buf.writeUUID(payload.birdId());
                    buf.writeResourceLocation(payload.dimension());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
