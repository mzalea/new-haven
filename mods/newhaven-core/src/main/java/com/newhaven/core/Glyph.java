package com.newhaven.core;

/**
 * The separators used in New Haven chat lines. Kept to characters the client font renders cleanly.
 * Public chat, join, leave, and death use a plain muted {@code ": "} ({@link Msg#SEP}); the arrow
 * here frames the two names in a private message.
 */
public final class Glyph {
    private Glyph() {}

    public static final String ARROW = " → "; // →  whisper from → to
}
