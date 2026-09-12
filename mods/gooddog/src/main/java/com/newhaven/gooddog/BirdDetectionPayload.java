package com.newhaven.gooddog;

import java.util.UUID;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server → client: the bird detected one or more nearby threats. Carries the block position of the nearest
 * threat and the total count. Bird identity and dimension isolate each source's temporary marker.
 * Owner-only — the server sends this only to the player whose bird made the detection.
 */
public record BirdDetectionPayload(UUID birdId, ResourceLocation dimension, int x, int y, int z,
                                   int count, int ttlTicks) implements CustomPacketPayload {

    public static final Type<BirdDetectionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(GoodDogMod.MOD_ID, "bird_detection"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BirdDetectionPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public BirdDetectionPayload decode(RegistryFriendlyByteBuf buf) {
                    UUID birdId = buf.readUUID();
                    ResourceLocation dimension = buf.readResourceLocation();
                    int x = buf.readInt();
                    int y = buf.readInt();
                    int z = buf.readInt();
                    int count = buf.readVarInt();
                    return new BirdDetectionPayload(birdId, dimension, x, y, z, count, buf.readVarInt());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, BirdDetectionPayload payload) {
                    buf.writeUUID(payload.birdId());
                    buf.writeResourceLocation(payload.dimension());
                    buf.writeInt(payload.x());
                    buf.writeInt(payload.y());
                    buf.writeInt(payload.z());
                    buf.writeVarInt(payload.count());
                    buf.writeVarInt(payload.ttlTicks());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
