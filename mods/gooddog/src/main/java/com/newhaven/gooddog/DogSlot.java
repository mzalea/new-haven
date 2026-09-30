package com.newhaven.gooddog;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;

/**
 * One dog's slot in a player's pack — the authoritative identity that outlives
 * the wolf entity. {@code dogId} is stable across a runaway/return; the live
 * Wolf carries a {@code DOG_ID} back-pointer ({@link ModAttachments}).
 *
 * <p>{@code home} is a {@link GlobalPos} so it stays dimension-correct.
 * {@code returnDay} is the world day-index an AWAY dog is due home on (-1 when
 * HOME). {@code body} is the wolf's full saved entity data (same UUID, coat,
 * collar, armor, everything) taken as it ran off, so the dog that comes home is
 * the same wolf, not a lookalike. Empty while HOME, and for dogs that ran off
 * before snapshots existed (those come home as a fresh wolf).
 */
public record DogSlot(UUID dogId, String name, Optional<GlobalPos> home,
                      DogStatus status, Optional<UUID> lastEntityUuid, long returnDay,
                      Optional<CompoundTag> body) {

    public static final Codec<DogSlot> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("dog_id").forGetter(DogSlot::dogId),
            Codec.STRING.optionalFieldOf("name", "").forGetter(DogSlot::name),
            GlobalPos.CODEC.optionalFieldOf("home").forGetter(DogSlot::home),
            DogStatus.CODEC.optionalFieldOf("status", DogStatus.HOME).forGetter(DogSlot::status),
            UUIDUtil.CODEC.optionalFieldOf("last_entity").forGetter(DogSlot::lastEntityUuid),
            Codec.LONG.optionalFieldOf("return_day", -1L).forGetter(DogSlot::returnDay),
            CompoundTag.CODEC.optionalFieldOf("body").forGetter(DogSlot::body)
    ).apply(i, DogSlot::new));

    /** A freshly registered dog: HOME, pointing at its live entity. */
    public static DogSlot fresh(UUID dogId, String name, Optional<GlobalPos> home, UUID entity) {
        return new DogSlot(dogId, name, home, DogStatus.HOME, Optional.of(entity), -1L, Optional.empty());
    }

    public boolean isHome() {
        return status == DogStatus.HOME;
    }

    public boolean isAway() {
        return status == DogStatus.AWAY;
    }

    public DogSlot awayUntil(long day, Optional<CompoundTag> snapshot) {
        return new DogSlot(dogId, name, home, DogStatus.AWAY, lastEntityUuid, day, snapshot);
    }

    public DogSlot cameHome(UUID newEntity) {
        return new DogSlot(dogId, name, home, DogStatus.HOME, Optional.of(newEntity), -1L, Optional.empty());
    }

    public DogSlot withName(String value) {
        return new DogSlot(dogId, value, home, status, lastEntityUuid, returnDay, body);
    }
}
