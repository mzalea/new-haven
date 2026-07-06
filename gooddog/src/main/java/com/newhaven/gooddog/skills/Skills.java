package com.newhaven.gooddog.skills;

import com.newhaven.gooddog.GoodDogMod;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Static skill registry. Phase 1 ships only A1 Crop Warden; the remaining
 * nodes from DOG_MOD_SPEC.md §4 land in Phase 3.
 */
public final class Skills {
    private static final Map<ResourceLocation, Skill> REGISTRY = new LinkedHashMap<>();

    public static final ResourceLocation CROP_WARDEN = register(
            new Skill(GoodDogMod.rl("crop_warden"), Skill.Branch.HOMESTEAD, 1, null));

    private static ResourceLocation register(Skill skill) {
        REGISTRY.put(skill.id(), skill);
        return skill.id();
    }

    @Nullable
    public static Skill get(ResourceLocation id) {
        return REGISTRY.get(id);
    }

    public static Collection<Skill> all() {
        return REGISTRY.values();
    }

    private Skills() {}
}
