package com.newhaven.gooddog.skills;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public record Skill(ResourceLocation id, Branch branch, int cost, @Nullable ResourceLocation prereq) {

    public enum Branch {
        HOMESTEAD,
        WILDS,
        GUARDIAN
    }
}
