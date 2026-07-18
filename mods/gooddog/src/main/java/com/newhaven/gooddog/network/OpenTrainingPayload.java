package com.newhaven.gooddog.network;

import com.newhaven.gooddog.GoodDogMod;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server → client: open (or refresh) the training screen for a dog, carrying
 * the snapshot the screen renders. Sent when the owner sneak-interacts with
 * their dog and again after every successful point spend so the open screen
 * stays in sync. The screen is a pure view; the server stays authoritative.
 */
public record OpenTrainingPayload(int entityId, int xp, int level, int points,
                                  List<ResourceLocation> skills,
                                  String career) implements CustomPacketPayload {

    /** Wire form of "no career declared" (see {@code Skill.Line.byKey}). */
    public static final String NO_CAREER = "";

    public static final Type<OpenTrainingPayload> TYPE =
            new Type<>(GoodDogMod.rl("open_training"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenTrainingPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, OpenTrainingPayload::entityId,
                    ByteBufCodecs.VAR_INT, OpenTrainingPayload::xp,
                    ByteBufCodecs.VAR_INT, OpenTrainingPayload::level,
                    ByteBufCodecs.VAR_INT, OpenTrainingPayload::points,
                    ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()), OpenTrainingPayload::skills,
                    ByteBufCodecs.STRING_UTF8, OpenTrainingPayload::career,
                    OpenTrainingPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
