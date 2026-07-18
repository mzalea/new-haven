package com.newhaven.gooddog.skills;

import com.newhaven.gooddog.GoodDogMod;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * The careers slate (DOG_MOD_SPEC.md §5): three lines, three nodes each, on
 * the fixed 1/2/4 ladder. Within a line the chain is command → job → ★story,
 * so a career reads 1+2+4 = 7 points; the other two lines' commands are
 * cross-line pickups at 1 each, making a finished dog's full-life spend
 * {@link #fullLifeSpend()} points. Registration order is preserved and used
 * as the display order within a line.
 *
 * <p>The v0.2 proving nodes (Crop Warden / Shepherd / Thick Fur) are retired;
 * their goal/attribute wiring patterns live on in {@link SkillGoalManager}.
 */
public final class Skills {
    private static final Map<ResourceLocation, Skill> REGISTRY = new LinkedHashMap<>();

    // Line W — WORKING (green), the job dog.
    public static final ResourceLocation FETCH = register(
            new Skill(GoodDogMod.rl("fetch"), Skill.Line.WORKING, Skill.Tier.COMMAND, null));
    public static final ResourceLocation HERD = register(
            new Skill(GoodDogMod.rl("herd"), Skill.Line.WORKING, Skill.Tier.JOB, FETCH));
    public static final ResourceLocation MUSTER = register(
            new Skill(GoodDogMod.rl("muster"), Skill.Line.WORKING, Skill.Tier.STORY, HERD));

    // Line G — PATROL (red), the PvE squadmate.
    public static final ResourceLocation ALERT = register(
            new Skill(GoodDogMod.rl("alert"), Skill.Line.PATROL, Skill.Tier.COMMAND, null));
    public static final ResourceLocation INTERCEPT = register(
            new Skill(GoodDogMod.rl("intercept"), Skill.Line.PATROL, Skill.Tier.JOB, ALERT));
    public static final ResourceLocation TAKE_HOLD = register(
            new Skill(GoodDogMod.rl("take_hold"), Skill.Line.PATROL, Skill.Tier.STORY, INTERCEPT));

    // Line C — TRAIL (blue), the scout, courier, and rescue dog.
    public static final ResourceLocation SCOUT = register(
            new Skill(GoodDogMod.rl("scout"), Skill.Line.TRAIL, Skill.Tier.COMMAND, null));
    public static final ResourceLocation COURIER = register(
            new Skill(GoodDogMod.rl("courier"), Skill.Line.TRAIL, Skill.Tier.JOB, SCOUT));
    public static final ResourceLocation LEAD_HOME = register(
            new Skill(GoodDogMod.rl("lead_home"), Skill.Line.TRAIL, Skill.Tier.STORY, COURIER));

    private static final int FULL_LIFE_SPEND = computeFullLifeSpend();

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

    /** Skills in the given line, in registration (display) order. */
    public static List<Skill> byLine(Skill.Line line) {
        List<Skill> out = new ArrayList<>();
        for (Skill s : REGISTRY.values()) {
            if (s.line() == line) {
                out.add(s);
            }
        }
        return out;
    }

    /**
     * The most a single dog can ever spend: every cross-line command plus the
     * priciest line's career-locked nodes. The level curve grants exactly this
     * many points across a full life (§5 point math), so a finished dog ends
     * with zero unspent.
     */
    public static int fullLifeSpend() {
        return FULL_LIFE_SPEND;
    }

    private static int computeFullLifeSpend() {
        int commands = 0;
        Map<Skill.Line, Integer> careers = new EnumMap<>(Skill.Line.class);
        for (Skill s : REGISTRY.values()) {
            if (s.tier().careerLocked()) {
                careers.merge(s.line(), s.cost(), Integer::sum);
            } else {
                commands += s.cost();
            }
        }
        return commands + careers.values().stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    private Skills() {}
}
