package com.newhaven.hearthfolk.role.fisher;

/**
 * Scaffold for the GoFish behavior (spec §4.2.2): walk to fishing spot, sit
 * (ArmorStand mount), cast, reel, catch moments, deposit. NOT YET BUILT.
 *
 * <p>Blocked on the owner-type bobber mixin spike: vanilla {@code FishingHook}
 * hard-casts its owner to {@code Player} and discards the hook the instant the
 * owner is null — a minimal mixin relaxing {@code getPlayerOwner}/{@code tick}
 * to accept a mob owner is the unresolved prerequisite. See NEEDS-EYES.md for
 * the client render unknowns (prior art: Create's Deployer fails with "null is
 * not a valid owner" on client). The particle/sound stagecraft and sitting pose
 * ship regardless (§4.2.2 plan B).
 *
 * <p>This placeholder class marks the intended entry point so the package
 * skeleton is visible in the repo. Delete and replace when the mixin spike is
 * resolved.
 */
public final class FisherGoFish {

    private FisherGoFish() {}
}
