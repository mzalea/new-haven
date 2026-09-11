package com.newhaven.core.quests;

import com.newhaven.core.NewHavenCoreMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server → client sync of the quest-firsts ledger. Two shapes carried by {@link #incremental}:
 * a full snapshot (sent on login, {@code incremental=false}) and a single freshly-claimed first
 * ({@code incremental=true}) broadcast to everyone the moment it lands. The body is the ledger's JSON
 * (see {@link QuestFirstsLedger}); a generous UTF cap keeps a full authored-pack snapshot well within
 * one packet.
 */
public record QuestFirstsSyncPayload(String json, boolean incremental) implements CustomPacketPayload {

    // Generous headroom: New Haven's authored quest set is tens of entries; this caps far above that.
    private static final int MAX_JSON = 2_000_000;

    public static final Type<QuestFirstsSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(NewHavenCoreMod.MOD_ID, "quest_firsts_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, QuestFirstsSyncPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public QuestFirstsSyncPayload decode(RegistryFriendlyByteBuf buffer) {
                    String json = buffer.readUtf(MAX_JSON);
                    boolean incremental = buffer.readBoolean();
                    return new QuestFirstsSyncPayload(json, incremental);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buffer, QuestFirstsSyncPayload payload) {
                    buffer.writeUtf(payload.json(), MAX_JSON);
                    buffer.writeBoolean(payload.incremental());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Runs on the client: fold the snapshot/increment into the client mirror. */
    public static void handle(QuestFirstsSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> QuestFirstsClientCache.apply(payload.json(), payload.incremental()));
    }
}
