package com.newhaven.core;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;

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

    /** A player's display name in their chosen (or UUID-default) {@link NameColor}. */
    public static MutableComponent name(ServerPlayer player) {
        return tint(player.getGameProfile().getName(), colorOf(player).rgb);
    }

    /** {@code │ Name » body} — the standard public-chat line. */
    public static MutableComponent chat(ServerPlayer from, String body) {
        return Component.empty()
                .append(tint(Glyph.BAR, Palette.DIVIDER))
                .append(name(from))
                .append(tint(Glyph.SEP, Palette.DIVIDER))
                .append(tint(body, Palette.BODY));
    }

    /** {@code │ From → To » body} — a private message, shown identically to sender and recipient. */
    public static MutableComponent whisper(ServerPlayer from, ServerPlayer to, String body) {
        return Component.empty()
                .append(tint(Glyph.BAR, Palette.DIVIDER))
                .append(name(from))
                .append(tint(Glyph.ARROW, Palette.WHISPER))
                .append(name(to))
                .append(tint(Glyph.SEP, Palette.DIVIDER))
                .append(tint(body, Palette.BODY));
    }

    /** {@code › Name joined the server}. */
    public static MutableComponent join(ServerPlayer player) {
        return Component.empty()
                .append(tint(Glyph.IN, Palette.JOIN))
                .append(name(player))
                .append(tint(" joined the server", Palette.MUTED));
    }

    /** {@code ‹ Name left the server}. */
    public static MutableComponent leave(ServerPlayer player) {
        return Component.empty()
                .append(tint(Glyph.OUT, Palette.LEAVE))
                .append(name(player))
                .append(tint(" left the server", Palette.MUTED));
    }

    /**
     * {@code │ <vanilla death message>} — keeps Mojang's full death-message variety (and its
     * attacker/name hovers) intact, wrapped in the death tone with the leading bar. The vanilla
     * message's own name segments keep any style they carry; uncolored text inherits the death tone.
     */
    public static MutableComponent death(Component vanilla) {
        return Component.empty()
                .append(tint(Glyph.BAR, Palette.DIVIDER))
                .append(vanilla.copy().withStyle(style ->
                        style.getColor() == null ? style.withColor(TextColor.fromRgb(Palette.DEATH)) : style));
    }

    /** {@code ✦ body} — a server announcement. */
    public static MutableComponent announce(String body) {
        return Component.empty()
                .append(tint(Glyph.STAR, Palette.ACCENT))
                .append(tint(body, Palette.MUTED));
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
