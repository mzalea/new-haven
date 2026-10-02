package com.newhaven.followers;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

/**
 * Which animals can be followers is data: the
 * {@code newhaven_followers:party_members} entity_type tag
 * ({@code data/newhaven_followers/tags/entity_type/party_members.json}). Modded
 * entries there are {@code required: false} so the tag loads without them.
 */
public final class FollowerTags {

    public static final TagKey<EntityType<?>> PARTY_MEMBERS =
            TagKey.create(Registries.ENTITY_TYPE, NewHavenFollowersMod.rl("party_members"));

    private FollowerTags() {}
}
