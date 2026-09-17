package com.newhaven.core;

/**
 * New Haven chat palette — muted, earthy truecolor (hex RGB, not the 16 vanilla codes) tuned for a
 * calm read against the dark chat backdrop. Grouped by role: line structure, event lines, and
 * command feedback. Name colors live in {@link NameColor}; these are the fixed accents around them.
 */
public final class Palette {
    private Palette() {}

    // structure — deliberately neutral so text stays readable; only MUTED nudged up off "too dark"
    public static final int DIVIDER = 0x7A6E62; // separators
    public static final int BODY    = 0xCFC5B8; // message text
    public static final int NAME    = 0xE6DCCC; // fallback, unmigrated players
    public static final int MUTED   = 0x938A7E; // "joined the server" etc.

    // events — a touch more saturated so they read as their color, not gray
    public static final int JOIN    = 0x8EB075;
    public static final int LEAVE   = 0xB28065;
    public static final int DEATH   = 0xC3604C;
    public static final int WHISPER = 0xA391AB;

    // feedback
    public static final int ACCENT  = 0xCEA47A; // announcements
    public static final int SUCCESS = 0xA1B77C;
    public static final int ERROR   = 0xD2695C;
}
