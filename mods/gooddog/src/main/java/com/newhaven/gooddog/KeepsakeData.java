package com.newhaven.gooddog;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The identity a keepsake collar carries home from a downed dog: the owner it
 * belongs to, its name, and the home spot to revive it at. Stored as a data
 * component on the collar item so it survives being dropped, picked up, and
 * carried, and is queryable over RCON.
 */
public record KeepsakeData(Optional<UUID> owner, String name, Optional<BlockPos> home) {

    public static final Codec<KeepsakeData> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(KeepsakeData::owner),
            Codec.STRING.optionalFieldOf("name", "").forGetter(KeepsakeData::name),
            BlockPos.CODEC.optionalFieldOf("home").forGetter(KeepsakeData::home)
    ).apply(i, KeepsakeData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, KeepsakeData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);
}
