package com.newhaven.gooddog;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * Immutable per-dog training state, stored as a data attachment on the Wolf
 * entity (server-authoritative; survives save/load and applies to wolves
 * tamed before the mod was installed).
 */
public record DogTraining(int xp, int level, int unspentPoints,
                          Set<ResourceLocation> unlockedSkills,
                          Map<String, Long> cooldowns) {

    public static final DogTraining DEFAULT = new DogTraining(0, 0, 0, Set.of(), Map.of());

    public static final Codec<DogTraining> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("xp").forGetter(DogTraining::xp),
            Codec.INT.fieldOf("level").forGetter(DogTraining::level),
            Codec.INT.fieldOf("unspent_points").forGetter(DogTraining::unspentPoints),
            ResourceLocation.CODEC.listOf()
                    .xmap(l -> (Set<ResourceLocation>) new HashSet<>(l), List::copyOf)
                    .fieldOf("unlocked_skills").forGetter(DogTraining::unlockedSkills),
            Codec.unboundedMap(Codec.STRING, Codec.LONG)
                    .fieldOf("cooldowns").forGetter(DogTraining::cooldowns)
    ).apply(i, DogTraining::new));

    public boolean hasSkill(ResourceLocation id) {
        return unlockedSkills.contains(id);
    }

    public DogTraining withProgress(int xp, int level, int unspentPoints) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns);
    }

    public DogTraining withSkill(ResourceLocation id, int pointsSpent) {
        Set<ResourceLocation> skills = new HashSet<>(unlockedSkills);
        skills.add(id);
        return new DogTraining(xp, level, unspentPoints - pointsSpent, skills, cooldowns);
    }

    /**
     * Refund every skill point (one per level earned) and forget all unlocked
     * skills, keeping XP/level and cooldowns. Backs the Retraining Biscuit and
     * {@code /gooddog reset}.
     */
    public DogTraining reset() {
        return new DogTraining(xp, level, level, Set.of(), cooldowns);
    }

    public DogTraining withCooldown(String key, long expiresAtGameTime) {
        Map<String, Long> map = new HashMap<>(cooldowns);
        map.put(key, expiresAtGameTime);
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, map);
    }

    public boolean onCooldown(String key, long nowGameTime) {
        Long expires = cooldowns.get(key);
        return expires != null && nowGameTime < expires;
    }
}
