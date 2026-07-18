package com.newhaven.gooddog.network;

import com.newhaven.gooddog.GoodDogMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client → server: request to unlock a skill on a dog from the training
 * screen. The server re-validates ownership and the unlock rules before
 * applying anything — the client is never trusted.
 */
public record SpendPointPayload(int entityId, ResourceLocation skillId) implements CustomPacketPayload {

    public static final Type<SpendPointPayload> TYPE =
            new Type<>(GoodDogMod.rl("spend_point"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SpendPointPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, SpendPointPayload::entityId,
                    ResourceLocation.STREAM_CODEC, SpendPointPayload::skillId,
                    SpendPointPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
