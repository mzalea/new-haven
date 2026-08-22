package com.newhaven.inventory.net;

import com.newhaven.inventory.NewHavenInventory;
import com.newhaven.inventory.ops.InventoryAction;
import com.newhaven.inventory.ops.MenuInventoryOps;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record InventoryActionPayload(int containerId, InventoryAction action) implements CustomPacketPayload {
    private static final Map<ServerPlayer, Integer> LAST_ACTION_TICK = new WeakHashMap<>();

    public static final Type<InventoryActionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(NewHavenInventory.MOD_ID, "inventory_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryActionPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public InventoryActionPayload decode(RegistryFriendlyByteBuf buffer) {
                    return new InventoryActionPayload(buffer.readVarInt(), buffer.readEnum(InventoryAction.class));
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buffer, InventoryActionPayload payload) {
                    buffer.writeVarInt(payload.containerId());
                    buffer.writeEnum(payload.action());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(InventoryActionPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            Integer previousTick = LAST_ACTION_TICK.put(player, player.tickCount);
            if (previousTick != null && previousTick == player.tickCount) {
                return;
            }
            MenuInventoryOps.apply(player, payload.containerId(), payload.action());
        }
    }
}
