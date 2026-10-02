package com.newhaven.followers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;

/**
 * The back-pointer a live follower carries ({@link FollowerAttachments#LINK}):
 * which slot it is, plus a copy of its mode and anchor so its goals keep working
 * while the owner is offline. The owner's roster is the truth; reconcile
 * re-syncs this copy every second while the owner is online.
 */
public record FollowerLink(UUID followerId, FollowerMode mode, Optional<GlobalPos> anchor) {

    public static final Codec<FollowerLink> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(FollowerLink::followerId),
            FollowerMode.CODEC.optionalFieldOf("mode", FollowerMode.STAY).forGetter(FollowerLink::mode),
            GlobalPos.CODEC.optionalFieldOf("anchor").forGetter(FollowerLink::anchor)
    ).apply(i, FollowerLink::new));
}
