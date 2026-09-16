package com.newhaven.core;

/**
 * The small set of separators that frame every New Haven chat line. All are single-codepoint
 * Unicode punctuation the bundled client font (Open Sans, with Unifont fallback) renders cleanly,
 * so no player sees missing-character boxes.
 */
public final class Glyph {
    private Glyph() {}

    public static final String BAR   = "│ "; // │  leading bar
    public static final String SEP   = " » ";  // »  name → body
    public static final String DOT   = " · ";  // ·  inline separator
    public static final String IN    = "› ";  // ›  join marker
    public static final String OUT   = "‹ ";  // ‹  leave marker
    public static final String STAR  = "✦ ";  // ✦  announcement marker
    public static final String ARROW = " → ";  // →  whisper from → to
}
