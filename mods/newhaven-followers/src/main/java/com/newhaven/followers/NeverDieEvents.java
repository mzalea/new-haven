package com.newhaven.followers;

import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

public final class NeverDieEvents {

    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        Follower f = Followers.owned(event.getEntity()).orElse(null);
        if (f == null) {
            return;
        }
        event.setCanceled(true);
        Mob mob = f.mob();
        UUID ownerUuid = f.ownerUuid().orElseThrow();
        long returnDay = level.getDayTime() / 24000L + 1;
        Away.get(level.getServer()).add(ownerUuid, returnDay, body(mob));

        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (owner != null) {
            owner.displayClientMessage(owner.getRespawnPosition() != null
                    ? Text.ranAway(Text.name(mob))
                    : Text.ranAwayNoBed(Text.name(mob)), false);
        }
        SoundEvent sound = runawaySound(mob);
        if (sound != null) {
            level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), sound, SoundSource.NEUTRAL, 0.8F, 1.2F);
        } else {
            mob.playAmbientSound();
        }
        level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY() + 0.4, mob.getZ(), 12, 0.3, 0.3, 0.3, 0.02);
        mob.discard();
    }

    static CompoundTag body(Mob mob) {
        CompoundTag body = mob.saveWithoutId(new CompoundTag());
        body.putString("id", EntityType.getKey(mob.getType()).toString());
        body.remove("leash");
        body.remove("Passengers");
        return body;
    }

    private static SoundEvent runawaySound(Mob mob) {
        EntityType<?> type = mob.getType();
        if (type == EntityType.WOLF) {
            return SoundEvents.WOLF_WHINE;
        }
        if (type == EntityType.CAT) {
            return SoundEvents.CAT_HISS;
        }
        if (type == EntityType.PARROT) {
            return SoundEvents.PARROT_HURT;
        }
        if (type == EntityType.HORSE) {
            return SoundEvents.HORSE_ANGRY;
        }
        return null;
    }

    private NeverDieEvents() {}
}
