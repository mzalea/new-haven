package com.newhaven.core;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.CommonHooks;

/**
 * Builders for every New Haven chat line. Each line is assembled per-segment from {@link Palette}
 * colors and {@link Glyph} separators so the divider, name, and body each carry their own tone.
 * These produce plain (server-composed) components: public chat and the event lines below are
 * broadcast as system messages, which is why the whole line — not just the name — can be styled.
 *
 * <p>Colored text is built with truecolor {@link TextColor#fromRgb(int)} rather than the 16 vanilla
 * formatting codes, so the palette renders exactly as specified.
 */
public final class Msg {
    private Msg() {}

    /** A single run of text in one truecolor. */
    public static MutableComponent tint(String text, int color) {
        return Component.literal(text).withStyle(style -> style.withColor(TextColor.fromRgb(color)));
    }

    /**
     * A player's display name in their chosen (or UUID-default) {@link NameColor}, carrying the same
     * interactions a vanilla chat name has — and one better: click suggests {@code /tell <name> }
     * (fills the box, never fires on its own), hover shows the name + a prompt, and shift-click
     * inserts the bare name. Composed public chat would otherwise drop all three.
     */
    public static MutableComponent name(ServerPlayer player) {
        String handle = player.getGameProfile().getName();
        int rgb = colorOf(player).rgb;
        Component hover = tint(handle, rgb).append(tint("\nClick to message", Palette.MUTED));
        return tint(handle, rgb).withStyle(style -> style
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tell " + handle + " "))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover))
                .withInsertion(handle));
    }

    /**
     * The {@code ": "} that separates a name from its message. Toned {@link Palette#DIVIDER} — with
     * no bar or glyph left in the line, the colon is the only structural mark, so it sits one step
     * below {@code MUTED} rather than level with it.
     */
    public static final String SEP = ": ";

    /**
     * {@code Name: body} — the standard public-chat line. The body runs through NeoForge's
     * {@code newChatWithLinks} so any URL a player types stays a clickable link; the surrounding
     * body text inherits the body tone while each link keeps its own underline/blue.
     */
    public static MutableComponent chat(ServerPlayer from, String body) {
        return Component.empty()
                .append(name(from))
                .append(tint(SEP, Palette.DIVIDER))
                .append(Component.empty().withStyle(style -> style.withColor(TextColor.fromRgb(Palette.BODY)))
                        .append(CommonHooks.newChatWithLinks(body)));
    }

    /** {@code From → To: body} — a private message, shown identically to sender and recipient. */
    public static MutableComponent whisper(ServerPlayer from, ServerPlayer to, String body) {
        return Component.empty()
                .append(name(from))
                .append(tint(Glyph.ARROW, Palette.WHISPER))
                .append(name(to))
                .append(tint(SEP, Palette.DIVIDER))
                .append(tint(body, Palette.BODY));
    }

    /** {@code Name joined the server}. */
    public static MutableComponent join(ServerPlayer player) {
        return Component.empty()
                .append(name(player))
                .append(tint(" joined the server", Palette.MUTED));
    }

    /** {@code Name left the server}. */
    public static MutableComponent leave(ServerPlayer player) {
        return Component.empty()
                .append(name(player))
                .append(tint(" left the server", Palette.MUTED));
    }

    /**
     * Keeps Mojang's full death-message variety (and its attacker/name hovers) intact, only tinting
     * it into the death tone. The vanilla message's own name segments keep any style they carry;
     * uncolored text inherits the death tone.
     */
    public static MutableComponent death(Component vanilla) {
        return vanilla.copy().withStyle(style ->
                style.getColor() == null ? style.withColor(TextColor.fromRgb(Palette.DEATH)) : style);
    }

    /** {@code body} — a server announcement, in the accent tone. */
    public static MutableComponent announce(String body) {
        return tint(body, Palette.ACCENT);
    }

    /** Command feedback: an affirmative line. */
    public static MutableComponent success(String body) {
        return tint(body, Palette.SUCCESS);
    }

    /** Command feedback: an error line. */
    public static MutableComponent error(String body) {
        return tint(body, Palette.ERROR);
    }

    /** A player's effective name color — their stored choice, or their stable UUID default. */
    public static NameColor colorOf(ServerPlayer player) {
        return ChatColorsSavedData.get(player.serverLevel()).nameColor(player.getUUID());
    }
}
