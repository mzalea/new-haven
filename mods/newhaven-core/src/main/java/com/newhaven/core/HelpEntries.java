package com.newhaven.core;

import java.util.List;

/** The command descriptions and permission levels shown by {@code /help}. */
public final class HelpEntries {

    private HelpEntries() {}

    public record Entry(String usage, String summary, int requiredPermissionLevel) {}

    // Ordered player-first so the everyday commands lead. Keep in sync with the command registrations:
    // HelpCommand, ColorCommand, FeedbackCommand, ScoutCommand, GoodDogCommands, RepopCalibrationCommands.
    private static final List<Entry> ALL = List.of(
            new Entry("/help", "List the server commands you can use", 0),
            new Entry("/help <command>", "Look up a command's usage", 0),
            new Entry("/color [name|default]", "Preview readable chat-name colors or set your own (reset: default)", 0),
            new Entry("/feedback <message>", "Send a note to the New Haven crew (opens a tracked issue)", 0),
            new Entry("/scout", "Send your tamed Naturalist bird to watch for visible threats for 60 seconds", 0),
            new Entry("/scout recall", "Stop your bird's threat alerts (does not teleport it)", 0),
            new Entry("/gooddog dismiss <confirm|keep>", "Answer the shear-dismiss prompt for a tamed dog", 0),
            new Entry("/gooddog ...", "Manage never-die dogs: register, list, bring home, reconcile", 2),
            new Entry("/repopcal ...", "Tune wildlife repopulation, spawn caps, and the spawn authority", 2));

    /** The entries a source at {@code permissionLevel} may run, in registry order. */
    public static List<Entry> visibleTo(int permissionLevel) {
        return ALL.stream().filter(entry -> permissionLevel >= entry.requiredPermissionLevel()).toList();
    }
}
