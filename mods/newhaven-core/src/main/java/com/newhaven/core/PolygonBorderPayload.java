package com.newhaven.core;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Sends the server's active polygon for the player's current dimension to their client. */
public record PolygonBorderPayload(ResourceLocation dimension, List<PolygonBorder.Point> vertices)
        implements CustomPacketPayload {
    public static final Type<PolygonBorderPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(NewHavenCoreMod.MOD_ID, "polygon_border"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PolygonBorderPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public PolygonBorderPayload decode(RegistryFriendlyByteBuf buffer) {
            ResourceLocation dimension = buffer.readResourceLocation();
            int count = buffer.readVarInt();
            if (count < 0 || count > 256 || count == 1 || count == 2)
                throw new io.netty.handler.codec.DecoderException("Invalid polygon point count: " + count);
            List<PolygonBorder.Point> vertices = new ArrayList<>(count);
            for (int i = 0; i < count; i++) vertices.add(new PolygonBorder.Point(buffer.readDouble(), buffer.readDouble()));
            return new PolygonBorderPayload(dimension, List.copyOf(vertices));
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buffer, PolygonBorderPayload payload) {
            buffer.writeResourceLocation(payload.dimension());
            buffer.writeVarInt(payload.vertices().size());
            for (PolygonBorder.Point point : payload.vertices()) {
                buffer.writeDouble(point.x());
                buffer.writeDouble(point.z());
            }
        }
    };

    public PolygonBorderPayload {
        vertices = List.copyOf(vertices);
        // Bound packet allocations and reject nonfinite/self-intersecting geometry before rendering.
        PolygonBorder.parse(vertices.stream().map(point -> point.x() + "," + point.z()).toList());
    }

    public static PolygonBorderPayload forLevel(ServerLevel level) {
        PolygonBorder border = PolygonBorders.get(level);
        return new PolygonBorderPayload(level.dimension().location(), border == null ? List.of() : border.vertices());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(PolygonBorderPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> PolygonBorderRenderer.receive(payload));
    }
}
