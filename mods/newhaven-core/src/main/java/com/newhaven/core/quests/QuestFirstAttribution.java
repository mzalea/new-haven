package com.newhaven.core.quests;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Honest attribution of a quest completion to a single player. FTB's completion event carries a set of
 * candidate players (the ones it notified, or failing that the team's online members), not a single
 * "who did it". We only name a player when exactly one distinct candidate exists.
 *
 * <p>For a solo team (the common case) there is exactly one candidate. Empty or ambiguous candidate
 * lists yield {@link Optional#empty()}, so the caller records an UNKNOWN actor instead of inventing a
 * winner among teammates.
 */
public final class QuestFirstAttribution {

    /** A player who could be credited with the completion. */
    public record Candidate(UUID id, String name) {}

    private QuestFirstAttribution() {}

    /** The sole distinct candidate, or empty when attribution is absent or ambiguous. */
    public static Optional<Candidate> choose(List<Candidate> candidates) {
        Candidate sole = null;
        for (Candidate candidate : candidates) {
            if (candidate == null || candidate.id() == null) {
                continue;
            }
            if (sole == null) {
                sole = candidate;
            } else if (!sole.id().equals(candidate.id())) {
                return Optional.empty();
            }
        }
        return Optional.ofNullable(sole);
    }
}
