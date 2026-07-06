package com.newhaven.gooddog;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import com.newhaven.gooddog.skills.SkillGoalManager;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.entity.EntityTypeTest;
import java.util.Optional;

/**
 * Server-authoritative party/home roster (§6). The GUI party toggle and the
 * {@code /gooddog} roster commands both funnel through here so the party cap
 * and the bond act are enforced in exactly one place.
 *
 * <p>Bonded state, party membership, and home position all live on the dog's
 * {@link DogTraining} attachment rather than a per-player store, so the whole
 * system is drivable and assertable over RCON without a live player. The party
 * cap is enforced by counting a player's <em>loaded</em> bonded party dogs — in
 * real play a party dog follows the owner and is loaded, so this is exact; a dog
 * left in an unloaded chunk can't be a party dog by construction (it's home).
 */
public final class PackRoster {

    /** Outcome of a roster mutation; only the *_OK values change a dog. */
    public enum Result {
        BONDED_OK,
        ALREADY_BONDED,
        UNBONDED_OK,
        NOT_BONDED,
        JOINED_PARTY,
        ALREADY_IN_PARTY,
        PARTY_FULL,
        SWAPPED_IN,
        SENT_HOME,
        ALREADY_HOME
    }

    /** All loaded bonded party dogs owned by {@code owner}, excluding {@code exclude}. */
    public static List<? extends Wolf> partyDogs(ServerLevel level, UUID owner, Wolf exclude) {
        return level.getEntities(EntityTypeTest.forClass(Wolf.class), (Wolf w) ->
                w != exclude
                        && w.isAlive()
                        && owner.equals(w.getOwnerUUID())
                        && w.getData(ModAttachments.DOG_TRAINING).bonded()
                        && w.getData(ModAttachments.DOG_TRAINING).inParty());
    }

    public static int partyCount(Wolf dog) {
        UUID owner = dog.getOwnerUUID();
        if (owner == null || !(dog.level() instanceof ServerLevel level)) {
            return 0;
        }
        return partyDogs(level, owner, dog).size();
    }

    private static boolean hasRoom(Wolf dog) {
        return partyCount(dog) < GoodDogConfig.PARTY_CAP.get();
    }

    /**
     * Bond a tamed dog (§6): it becomes a trained dog eligible for XP, Composure
     * and Talents. Joins the party if there's room, otherwise stays home but
     * bonded. Records the dog's current spot as its home.
     */
    public static Result bond(Wolf dog) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (t.bonded()) {
            return Result.ALREADY_BONDED;
        }
        boolean room = hasRoom(dog);
        // Start the craving clock at bond time so a freshly bonded dog opens
        // wanting a meal with a full timer, not an instantly-stale craving.
        DogTraining next = t.withBonded(true)
                .withInParty(room)
                .withHome(Optional.of(dog.blockPosition()))
                .withCraving(DogTraining.CRAVING_MEAL, dog.level().getGameTime());
        dog.setData(ModAttachments.DOG_TRAINING, next);
        SkillGoalManager.sync(dog); // attach composure now that it's a trained dog
        return Result.BONDED_OK;
    }

    /** Unbond: back to a plain tamed wolf. Training data is kept on the attachment. */
    public static Result unbond(Wolf dog) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.bonded()) {
            return Result.NOT_BONDED;
        }
        dog.setData(ModAttachments.DOG_TRAINING, t.withBonded(false).withInParty(false));
        SkillGoalManager.sync(dog); // strip composure — it's a plain tamed wolf again
        return Result.UNBONDED_OK;
    }

    /**
     * Call a bonded dog into the party. If the party is full, {@code swapOut}
     * (if given and currently a party dog) is sent home to make room; otherwise
     * the call is rejected. Training is never touched by a swap.
     */
    public static Result callToParty(Wolf dog, Wolf swapOut) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.bonded()) {
            return Result.NOT_BONDED;
        }
        if (t.inParty()) {
            return Result.ALREADY_IN_PARTY;
        }
        if (hasRoom(dog)) {
            dog.setData(ModAttachments.DOG_TRAINING, t.withInParty(true));
            return Result.JOINED_PARTY;
        }
        if (swapOut != null && swapOut != dog) {
            DogTraining ot = swapOut.getData(ModAttachments.DOG_TRAINING);
            if (ot.bonded() && ot.inParty()) {
                swapOut.setData(ModAttachments.DOG_TRAINING,
                        ot.withInParty(false).withHome(Optional.of(swapOut.blockPosition())));
                dog.setData(ModAttachments.DOG_TRAINING, t.withInParty(true));
                return Result.SWAPPED_IN;
            }
        }
        return Result.PARTY_FULL;
    }

    /** Send a bonded party dog home, recording its current spot as home. */
    public static Result sendHome(Wolf dog) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.bonded()) {
            return Result.NOT_BONDED;
        }
        if (!t.inParty()) {
            return Result.ALREADY_HOME;
        }
        dog.setData(ModAttachments.DOG_TRAINING,
                t.withInParty(false).withHome(Optional.of(dog.blockPosition())));
        return Result.SENT_HOME;
    }

    private PackRoster() {}
}
