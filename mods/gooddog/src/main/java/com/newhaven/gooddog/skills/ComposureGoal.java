package com.newhaven.gooddog.skills;

import net.minecraft.world.entity.ai.goal.Goal;

/**
 * A level-gated Composure band attached to a dog (§4). Marks the band as active
 * on the dog's goal selector so the level→band framework is server-authoritative
 * and observable (via {@code /gooddog composure} and on save/load re-apply).
 *
 * <p>Phase 3 lands the ladder <em>framework</em>: the band goals attach and
 * detach at the right level boundaries and re-apply on load. Its {@link #canUse}
 * is {@code false}, so a band never actually drives the dog yet — that keeps it
 * from fighting vanilla's follow/sit slots or spamming the log while the
 * behaviours themselves (respectful follow distance, heel, hazard-sense, poise,
 * bonded anticipation) are tuned during the client "feel" pass. Dropping real
 * behaviour into each band later needs no change to the attachment path.
 */
public final class ComposureGoal extends Goal implements SkillGoalManager.GoodDogGoal {

    private final ComposureBand band;

    public ComposureGoal(ComposureBand band) {
        this.band = band;
    }

    public ComposureBand band() {
        return band;
    }

    @Override
    public boolean canUse() {
        return false;
    }
}
