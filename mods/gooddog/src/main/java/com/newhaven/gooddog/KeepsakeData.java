package com.newhaven.gooddog;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The permanent identity a keepsake collar carries home from a downed dog
 * (§3.3): the owner it belongs to, its name, and its banked {@link DogTraining}
 * already reduced to the "shaken" baseline (level/points/skills kept; XP bar and
 * positive states zeroed). Stored as a data component on the collar item so it
 * survives being dropped, picked up, and carried, and is queryable over RCON.
 */
public record KeepsakeData(Optional<UUID> owner, String name, DogTraining training) {

    public static final Codec<KeepsakeData> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(KeepsakeData::owner),
            Codec.STRING.optionalFieldOf("name", "").forGetter(KeepsakeData::name),
            DogTraining.CODEC.fieldOf("training").forGetter(KeepsakeData::training)
    ).apply(i, KeepsakeData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, KeepsakeData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);
}
