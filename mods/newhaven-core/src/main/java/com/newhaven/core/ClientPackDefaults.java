package com.newhaven.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Which pack-shipped resource packs a player's game turns on by itself, once. Default Options only
 * applies its pack list to a brand-new profile, so a pack added to the client pack later (Better Leaves,
 * 2026-10-09) would stay off for everyone who already plays. Each entry here is turned on the first time
 * the game sees it available, and after that the player's choice stands. It goes in where Default Options
 * puts it for a new profile: under the mods' own resources. Better Leaves ships leaf models for Dynamic
 * Trees' blocks too, made for stock Dynamic Trees; above the mods they replace the fork's own (tested
 * 2026-10-09: on top the crowns render flat, under mod_resources they are bushy).
 *
 * <p>Minecraft-free so the decision is unit-tested; {@link ClientPackDefaultsEvents} applies it.
 */
final class ClientPackDefaults {

    /** A shipped pack: the key remembered once it was applied, and the start of its id (the id carries the version). */
    record Shipped(String key, String idPrefix) {}

    static final List<Shipped> PACKS = List.of(new Shipped("better-leaves", "file/Better-Leaves"));

    /** The selection to switch to, and the key it used up; empty when nothing is due. */
    record Change(List<String> selected, String key) {}

    private ClientPackDefaults() {}

    static Optional<Change> next(List<String> selected, Collection<String> available, Set<String> applied) {
        for (Shipped p : PACKS) {
            if (applied.contains(p.key())) continue;
            Optional<String> id = available.stream().filter(a -> a.startsWith(p.idPrefix())).sorted().reduce((a, b) -> b);
            if (id.isEmpty()) continue;                         // not downloaded yet; try again next start
            if (selected.contains(id.get())) return Optional.of(new Change(selected, p.key()));   // already on: just remember
            List<String> out = new ArrayList<>(selected);
            out.add(below(out), id.get());
            return Optional.of(new Change(out, p.key()));
        }
        return Optional.empty();
    }

    /** Index just under the mods' resources; with no mod_resources entry, right after vanilla and the pack's own fixes. */
    static int below(List<String> selected) {
        int mods = selected.indexOf("mod_resources");
        if (mods >= 0) return mods;
        return Math.max(selected.indexOf("vanilla"), selected.indexOf("file/newhaven-client-fixes")) + 1;
    }
}
