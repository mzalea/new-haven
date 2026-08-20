package com.newhaven.gooddog;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * Server-authoritative registry of a player's Good Dogs. Registering a tamed
 * wolf marks it as tracked and records the spot it's standing on as its home;
 * the home is where its keepsake collar will revive it. All state lives on the
 * dog's {@link DogState} attachment, so the whole system is drivable and
 * assertable over RCON without a live player.
 */
public final class PackRoster {

    public enum Result { REGISTERED_OK, ALREADY_REGISTERED, FORGOTTEN_OK, NOT_REGISTERED }

    /** Register a tamed dog and record its current spot as home. */
    public static Result register(Wolf dog) {
        DogState s = dog.getData(ModAttachments.DOG_STATE);
        if (s.registered()) {
            return Result.ALREADY_REGISTERED;
        }
        dog.setData(ModAttachments.DOG_STATE,
                new DogState(true, Optional.of(dog.blockPosition())));
        return Result.REGISTERED_OK;
    }

    /** Move a registered dog's home to its current spot. False if not registered. */
    public static boolean setHome(Wolf dog) {
        DogState s = dog.getData(ModAttachments.DOG_STATE);
        if (!s.registered()) {
            return false;
        }
        dog.setData(ModAttachments.DOG_STATE, s.withHome(Optional.of(dog.blockPosition())));
        return true;
    }

    /** Forget a dog: back to a plain tamed wolf (it stops dropping a collar). */
    public static Result forget(Wolf dog) {
        DogState s = dog.getData(ModAttachments.DOG_STATE);
        if (!s.registered()) {
            return Result.NOT_REGISTERED;
        }
        dog.setData(ModAttachments.DOG_STATE, DogState.DEFAULT);
        return Result.FORGOTTEN_OK;
    }

    /** All loaded registered dogs owned by {@code owner}. */
    public static List<? extends Wolf> dogsOf(ServerLevel level, UUID owner) {
        return level.getEntities(EntityTypeTest.forClass(Wolf.class), (Wolf w) ->
                w.isAlive()
                        && owner.equals(w.getOwnerUUID())
                        && w.getData(ModAttachments.DOG_STATE).registered());
    }

    private PackRoster() {}
}
