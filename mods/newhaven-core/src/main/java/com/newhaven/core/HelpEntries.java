package com.newhaven.core;

import java.util.List;

/** The curated everyday command descriptions shown by bare {@code /help}. */
public final class HelpEntries {

    private HelpEntries() {}

    public record Entry(String usage, String summary, int requiredPermissionLevel) {}

    // Keep the root listing compact even for operators. Other commands remain
    // discoverable through the existing /help <command> lookup.
    private static final List<Entry> ALL = List.of(
            new Entry("/help", "List everyday server commands", 0),
            new Entry("/help <command>", "Look up a command's usage", 0),
            new Entry("/color [name|default]", "Choose a chat-name color; default restores your stable UUID color", 0),
            new Entry("/feedback <message>", "Send a note to the New Haven crew (opens a tracked issue)", 0));

    /** The entries a source at {@code permissionLevel} may run, in registry order. */
    public static List<Entry> visibleTo(int permissionLevel) {
        return ALL.stream().filter(entry -> permissionLevel >= entry.requiredPermissionLevel()).toList();
    }
}
