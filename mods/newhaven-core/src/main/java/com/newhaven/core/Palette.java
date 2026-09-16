package com.newhaven.core;

/**
 * New Haven chat palette — muted, earthy truecolor (hex RGB, not the 16 vanilla codes) tuned for a
 * calm read against the dark chat backdrop. Grouped by role: line structure, event lines, and
 * command feedback. Name colors live in {@link NameColor}; these are the fixed accents around them.
 */
public final class Palette {
    private Palette() {}

    // structure
    public static final int DIVIDER = 0x7A6E62; // │ · » separators
    public static final int BODY    = 0xCFC5B8; // message text
    public static final int NAME    = 0xE6DCCC; // fallback, unmigrated players
    public static final int MUTED   = 0x8C8276; // "joined the server" etc.

    // events
    public static final int JOIN    = 0x8FA97C;
    public static final int LEAVE   = 0xA9836E;
    public static final int DEATH   = 0xB5695A;
    public static final int WHISPER = 0xA294A8;

    // feedback
    public static final int ACCENT  = 0xC4A484; // announcements
    public static final int SUCCESS = 0x9FB083;
    public static final int ERROR   = 0xC4746A;
}
