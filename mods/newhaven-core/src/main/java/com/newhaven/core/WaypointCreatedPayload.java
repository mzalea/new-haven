package com.newhaven.core;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** One whitelisted, reward-free client observation. No client-selected stat, quest, or amount. */
public record WaypointCreatedPayload() implements CustomPacketPayload {
    public static final WaypointCreatedPayload INSTANCE = new WaypointCreatedPayload();
    public static final Type<WaypointCreatedPayload> TYPE = new Type<>(OnboardingStats.WAYPOINT_CREATED.getId());
    public static final StreamCodec<RegistryFriendlyByteBuf, WaypointCreatedPayload> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<WaypointCreatedPayload> type() {
        return TYPE;
    }

    public static void handle(WaypointCreatedPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            OnboardingStats.observe(player, OnboardingStats.WAYPOINT_CREATED);
        }
    }
}
