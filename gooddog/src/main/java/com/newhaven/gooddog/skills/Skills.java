package com.newhaven.gooddog.skills;

import com.newhaven.gooddog.GoodDogMod;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Static skill registry — the tree structure the unlock system and the
 * (Phase 2) training screen read. Registration order is preserved and used as
 * the display order within a branch.
 *
 * <p>Nodes are declared here (id / branch / cost / prereq) independently of
 * their in-world effect: A1 Crop Warden is wired up in {@link SkillGoalManager},
 * while A2 and C1 are declared so the tree has a real prereq chain and a second
 * branch to validate against. Their gameplay effects are chosen and implemented
 * later; unlocking them is legal but currently does nothing. The rest of
 * DOG_MOD_SPEC.md §4 fills in from here.
 */
public final class Skills {
    private static final Map<ResourceLocation, Skill> REGISTRY = new LinkedHashMap<>();

    // A1 — implemented (SkillGoalManager adds the Crop Warden goal on unlock).
    public static final ResourceLocation CROP_WARDEN = register(
            new Skill(GoodDogMod.rl("crop_warden"), Skill.Branch.HOMESTEAD, 1, null));

    // A2 — declared: requires A1. Effect TBD.
    public static final ResourceLocation SHEPHERD = register(
            new Skill(GoodDogMod.rl("shepherd"), Skill.Branch.HOMESTEAD, 1, CROP_WARDEN));

    // C1 — declared: independent Guardian-branch root. Effect TBD.
    public static final ResourceLocation THICK_FUR = register(
            new Skill(GoodDogMod.rl("thick_fur"), Skill.Branch.GUARDIAN, 1, null));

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

    /** Skills in the given branch, in registration (display) order. */
    public static List<Skill> byBranch(Skill.Branch branch) {
        List<Skill> out = new ArrayList<>();
        for (Skill s : REGISTRY.values()) {
            if (s.branch() == branch) {
                out.add(s);
            }
        }
        return out;
    }

    private Skills() {}
}
