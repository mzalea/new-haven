package com.newhaven.gooddog.patrol;

import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.signals.DogSignal;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.phys.AABB;

/**
 * Threat scanning + the three-class posture heuristic (§5 G1): creeper →
 * crouch-growl, ranged attacker → stiff-ears, group → forward stance. A lone
 * melee hostile reads as the forward stance too — the deferred per-mob
 * posture registry refines this, never adds a fourth channel.
 */
public final class Threats {

    /** Hostiles near the dog, nearest first. */
    public static List<Mob> scan(Wolf dog, double radius) {
        return dog.level().getEntitiesOfClass(Mob.class,
                        new AABB(dog.blockPosition()).inflate(radius),
                        m -> m.isAlive() && m instanceof Enemy)
                .stream()
                .sorted((a, b) -> Double.compare(dog.distanceToSqr(a), dog.distanceToSqr(b)))
                .toList();
    }

    /** The posture class for what the dog sees (§5 G1's three classes). */
    public static DogSignal classify(List<Mob> threats) {
        if (threats.size() >= GoodDogConfig.ALERT_GROUP_SIZE.get()) {
            return DogSignal.THREAT_GROUP;
        }
        Mob nearest = threats.get(0);
        if (nearest instanceof Creeper) {
            return DogSignal.THREAT_SNEAK;
        }
        if (nearest instanceof RangedAttackMob) {
            return DogSignal.THREAT_RANGED;
        }
        return DogSignal.THREAT_GROUP;
    }

    /** Boss check for Take Hold (§5 G3: no bosses, ever). */
    public static boolean isBoss(LivingEntity target) {
        return target.getType().is(net.neoforged.neoforge.common.Tags.EntityTypes.BOSSES);
    }

    private Threats() {}
}
