package com.newhaven.followers;

import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * A registered follower never dies. When it takes fatal damage the death is
 * canceled, its full entity data is saved, the entity is removed (no body, no
 * drops) and its slot flips to AWAY. It comes home at first light
 * ({@link Homecoming}). If the owner is offline the runaway is queued in
 * {@link Pending} and folded in on their next login. Plain tamed animals die
 * as usual.
 */
@EventBusSubscriber(modid = NewHavenFollowersMod.MOD_ID)
public final class NeverDieEvents {

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        Follower f = Followers.linked(event.getEntity()).orElse(null);
        if (f == null) {
            return;
        }
        UUID ownerUuid = f.ownerUuid().orElse(null);
        UUID id = f.link().get().followerId();
        if (ownerUuid == null) {
            return;
        }
        // It runs off, it doesn't die.
        event.setCanceled(true);
        Mob mob = f.mob();
        long returnDay = PartyRules.returnDayFor(level.getDayTime());
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (owner != null) {
            Roster.markAway(owner, f, returnDay);
            owner.displayClientMessage(owner.getRespawnPosition() != null
                    ? Text.ranAway(FollowerNames.of(mob))
                    : Text.ranAwayNoBed(FollowerNames.of(mob)), false);
        } else {
            Pending.get(level.getServer()).enqueue(ownerUuid, id, returnDay, Roster.snapshot(f));
        }
        SoundEvent sound = runawaySound(mob);
        if (sound != null) {
            level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), sound, SoundSource.NEUTRAL, 0.8F, 1.2F);
        } else {
            mob.playAmbientSound();
        }
        level.sendParticles(ParticleTypes.POOF,
                mob.getX(), mob.getY() + 0.4, mob.getZ(), 12, 0.3, 0.3, 0.3, 0.02);
        mob.discard();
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
