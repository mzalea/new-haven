package com.newhaven.core;

import java.util.List;

/** The command descriptions and permission levels shown by {@code /help}. */
public final class HelpEntries {

    private HelpEntries() {}

    public record Entry(String usage, String summary, int requiredPermissionLevel) {}

    // Ordered player-first so the everyday commands lead. Keep in sync with the command registrations:
    // HelpCommand, ColorCommand, FeedbackCommand, GoodDogCommands, RepopCalibrationCommands.
    // /scout is now op-only (players use the Pet Whistle item instead).
    private static final List<Entry> ALL = List.of(
            new Entry("/help", "List the server commands you can use", 0),
            new Entry("/help <command>", "Look up a command's usage", 0),
            new Entry("/color [name|default]", "Choose a chat-name color; default restores your stable UUID color", 0),
            new Entry("/feedback <message>", "Send a note to the New Haven crew (opens a tracked issue)", 0),
            new Entry("/gooddog ...", "Manage companions: list, bring home, dismiss, reconcile", 2),
            new Entry("/scout ...", "Admin: deploy or recall a bird scout (players use the Pet Whistle item)", 2),
            new Entry("/repopcal ...", "Tune wildlife repopulation, spawn caps, and the spawn authority", 2));

    /** The entries a source at {@code permissionLevel} may run, in registry order. */
    public static List<Entry> visibleTo(int permissionLevel) {
        return ALL.stream().filter(entry -> permissionLevel >= entry.requiredPermissionLevel()).toList();
    }
}
