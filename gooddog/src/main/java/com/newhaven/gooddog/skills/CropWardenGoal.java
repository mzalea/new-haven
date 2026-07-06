package com.newhaven.gooddog.skills;

import com.newhaven.gooddog.GoodDogConfig;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * A1 Crop Warden: while idling near farmland, the dog runs at rabbits,
 * foxes, and other configured pests to scare them off the crops. No damage
 * is dealt — proximity is enough (rabbits/foxes already flee wolves).
 */
public class CropWardenGoal extends Goal implements SkillGoalManager.GoodDogGoal {

    private static final int CHASE_TIMEOUT_TICKS = 200;
    private static final int CROP_SCAN_RANGE = 3;

    private final Wolf dog;
    @Nullable
    private Mob target;
    private int chaseTicks;

    public CropWardenGoal(Wolf dog) {
        this.dog = dog;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (dog.isOrderedToSit() || dog.isVehicle() || dog.getTarget() != null) {
            return false;
        }
        // Cheap throttle: full scan roughly once every 2 seconds.
        if (dog.getRandom().nextInt(reducedTickDelay(40)) != 0) {
            return false;
        }
        target = findPest();
        return target != null;
    }

    @Override
    public boolean canContinueToUse() {
        return target != null && target.isAlive()
                && !dog.isOrderedToSit()
                && chaseTicks < CHASE_TIMEOUT_TICKS
                && dog.distanceToSqr(target) < 32 * 32;
    }

    @Override
    public void start() {
        chaseTicks = 0;
        dog.playSound(SoundEvents.WOLF_GROWL, 0.6f, 1.0f);
    }

    @Override
    public void tick() {
        chaseTicks++;
        if (target == null) {
            return;
        }
        dog.getLookControl().setLookAt(target);
        if (chaseTicks % 10 == 1) {
            dog.getNavigation().moveTo(target, 1.2);
        }
        // A bark at close range makes the scare readable for players.
        if (chaseTicks % 30 == 0 && dog.distanceToSqr(target) < 9) {
            dog.level().playSound(null, dog.getX(), dog.getY(), dog.getZ(),
                    SoundEvents.WOLF_AMBIENT, SoundSource.NEUTRAL, 0.8f, 1.2f);
        }
    }

    @Override
    public void stop() {
        target = null;
        dog.getNavigation().stop();
    }

    @Nullable
    private Mob findPest() {
        int radius = GoodDogConfig.CROP_WARDEN_RADIUS.get();
        Set<EntityType<?>> pests = pestTypes();
        if (pests.isEmpty()) {
            return null;
        }
        List<Mob> candidates = dog.level().getEntitiesOfClass(Mob.class,
                dog.getBoundingBox().inflate(radius),
                m -> m.isAlive() && pests.contains(m.getType()) && isNearCrops(m));
        return candidates.stream()
                .min(Comparator.comparingDouble(dog::distanceToSqr))
                .orElse(null);
    }

    private Set<EntityType<?>> pestTypes() {
        return GoodDogConfig.CROP_WARDEN_MOBS.get().stream()
                .map(ResourceLocation::tryParse)
                .filter(id -> id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id))
                .map(BuiltInRegistries.ENTITY_TYPE::get)
                .collect(Collectors.toSet());
    }

    private boolean isNearCrops(Mob mob) {
        BlockPos center = mob.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-CROP_SCAN_RANGE, -1, -CROP_SCAN_RANGE),
                center.offset(CROP_SCAN_RANGE, 1, CROP_SCAN_RANGE))) {
            BlockState state = mob.level().getBlockState(pos);
            if (state.is(BlockTags.CROPS) || state.is(Blocks.FARMLAND)) {
                return true;
            }
        }
        return false;
    }
}
