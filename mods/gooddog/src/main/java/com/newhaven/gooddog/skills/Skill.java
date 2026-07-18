package com.newhaven.gooddog.skills;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * One node of the careers slate (DOG_MOD_SPEC.md §5, locked 2026-07-07).
 * The cost ladder is fixed by tier: 1pt = a command, 2pt = a job, 4pt = a
 * story. Commands are cross-line (any dog may learn any of the three); the
 * job and story of a line lock to the dog's declared career.
 */
public record Skill(ResourceLocation id, Line line, Tier tier, @Nullable ResourceLocation prereq) {

    /** The three career lines: W working (green), G patrol (red), C trail (blue). */
    public enum Line {
        WORKING,
        PATROL,
        TRAIL;

        /** Serialized/display form, e.g. {@code working}. */
        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        @Nullable
        public static Line byKey(String key) {
            for (Line line : values()) {
                if (line.key().equals(key)) {
                    return line;
                }
            }
            return null;
        }
    }

    /** The fixed point ladder: command 1, job 2, ★story 4. */
    public enum Tier {
        COMMAND(1),
        JOB(2),
        STORY(4);

        private final int cost;

        Tier(int cost) {
            this.cost = cost;
        }

        public int cost() {
            return cost;
        }

        /** Jobs and stories lock to the career; commands never do. */
        public boolean careerLocked() {
            return this != COMMAND;
        }
    }

    public int cost() {
        return tier.cost();
    }
}
