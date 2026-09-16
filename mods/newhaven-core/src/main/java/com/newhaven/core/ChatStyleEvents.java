package com.newhaven.core;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ServerChatEvent;

/**
 * Public-chat styling. Vanilla broadcasts {@code <name> message}; when styled chat is on we cancel
 * that broadcast and re-send the message as a composed system line ({@code │ Name » body}) so the
 * divider, the sender's {@link NameColor} name, and the body each carry their own tone (see
 * {@link Msg#chat}).
 *
 * <p>Re-broadcasting as a system message is a deliberate trade: it gives full control of the line's
 * appearance but drops vanilla's per-message cryptographic signature and the client "report chat"
 * affordance. That is acceptable for a small private server and is exactly why the whole feature sits
 * behind {@code chat.styled_presentation} — turning it off restores the stock signed, reportable chat.
 * Private messages keep the signed vanilla path (only their names are recolored); see
 * {@code ServerChatWhisperColorMixin}. Join/leave/death live in their own mixins.
 */
public final class ChatStyleEvents {
    private ChatStyleEvents() {}

    @SubscribeEvent
    public static void onServerChat(ServerChatEvent event) {
        if (!NewHavenCoreConfig.CHAT_STYLED_ENABLED.get()) {
            return;
        }
        ServerPlayer from = event.getPlayer();
        if (from == null) {
            return;
        }
        // Cancel vanilla's signed broadcast and re-send the composed line to everyone (sender included).
        event.setCanceled(true);
        from.server.getPlayerList().broadcastSystemMessage(Msg.chat(from, event.getRawText()), false);
    }
}
