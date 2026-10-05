package com.newhaven.followers;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class Homecoming {

    private static final int CHECK_INTERVAL = 20;

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            bringHome(player, false);
        }
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK_INTERVAL != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            bringHome(player, false);
        }
    }

    public static int bringHome(ServerPlayer owner, boolean now) {
        Away away = Away.get(owner.server);
        var runaways = away.of(owner.getUUID());
        if (runaways.isEmpty()) {
            return 0;
        }
        ResourceKey<Level> dim = owner.getRespawnDimension();
        ServerLevel level = dim == null ? null : owner.server.getLevel(dim);
        BlockPos bed = owner.getRespawnPosition();
        if (level == null || bed == null
                || !level.isLoaded(bed) || !level.areEntitiesLoaded(ChunkPos.asLong(bed))) {
            return 0;
        }
        long dayNow = level.getDayTime() / 24000L;
        int brought = 0;
        for (Away.Runaway r : runaways) {
            if ((now || dayNow >= r.returnDay()) && spawnAtBed(owner, r, level, bed)) {
                away.remove(owner.getUUID(), r);
                brought++;
            }
        }
        return brought;
    }

    private static boolean spawnAtBed(ServerPlayer owner, Away.Runaway r, ServerLevel level, BlockPos bed) {
        Entity created = EntityType.create(r.body(), level).orElse(null);
        Follower f = Followers.of(created).orElse(null);
        if (f == null) {
            NewHavenFollowersMod.LOGGER.warn("cannot rebuild follower {} for {}; dropping it",
                    r.body().getString("id"), owner.getGameProfile().getName());
            return true;
        }
        Mob mob = f.mob();
        BlockPos at = bed.above();
        mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.resetFallDistance();
        mob.clearFire();
        mob.removeAllEffects();
        mob.hurtTime = 0;
        mob.deathTime = 0;
        f.setOwner(owner.getUUID());
        f.anchor(Optional.of(GlobalPos.of(level.dimension(), bed)));
        f.setSitting(true);
        mob.setHealth(Mth.clamp(FollowersConfig.REVIVE_HEALTH.get().floatValue(), 1.0F, mob.getMaxHealth()));
        Party.remove(owner, mob.getUUID());
        if (!level.addFreshEntity(mob)) {
            // Same UUID already loaded: that is the follower, not a duplicate.
            Followers.of(level.getEntity(mob.getUUID())).ifPresent(FollowerGoals::apply);
            return true;
        }
        FollowerGoals.apply(f);
        owner.displayClientMessage(Text.cameHome(Text.name(mob)), false);
        return true;
    }

    private Homecoming() {}
}
