package com.newhaven.gooddog;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server → client: the bird detected one or more nearby threats. Carries the block position of the nearest
 * threat and the total count so the client can place a single minimap marker and annotate its label.
 * Owner-only — the server sends this only to the player whose bird made the detection.
 */
public record BirdDetectionPayload(int x, int y, int z, int count) implements CustomPacketPayload {

    public static final Type<BirdDetectionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(GoodDogMod.MOD_ID, "bird_detection"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BirdDetectionPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public BirdDetectionPayload decode(RegistryFriendlyByteBuf buf) {
                    int x = buf.readInt();
                    int y = buf.readInt();
                    int z = buf.readInt();
                    int count = buf.readVarInt();
                    return new BirdDetectionPayload(x, y, z, count);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, BirdDetectionPayload payload) {
                    buf.writeInt(payload.x());
                    buf.writeInt(payload.y());
                    buf.writeInt(payload.z());
                    buf.writeVarInt(payload.count());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
