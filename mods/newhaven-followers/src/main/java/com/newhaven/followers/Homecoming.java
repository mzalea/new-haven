package com.newhaven.followers;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Brings away followers home. A follower's home is its owner's bed (their respawn
 * point), so there is nothing to set by hand. Once a second (and on login) each
 * online owner's roster is reconciled: legacy gooddog data is migrated, offline
 * runaways are folded in from {@link Pending}, live followers' links are kept in
 * step with their slots, then any AWAY follower whose morning has come is loaded
 * back from the data saved as it ran off ({@link FollowerSlot#body}): the same
 * animal, staying at the bed, sitting if it can, at one heart, as soon as the
 * bed's chunk is loaded. No bed yet, or the bed not loaded: it waits and is
 * retried next second.
 */
@EventBusSubscriber(modid = NewHavenFollowersMod.MOD_ID)
public final class Homecoming {

    /** 1 s between sweeps, the same cadence as the calendar's dawn line. */
    private static final int CHECK_INTERVAL = 20;

    /** Entity types we've already complained about not existing (mod removed). */
    private static final Set<String> MISSING_TYPES = new HashSet<>();

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LegacyGoodDog.migrate(player);
            reconcile(player);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK_INTERVAL != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            reconcile(player);
        }
    }

    /** Fold in offline runaways, sync live links, then spawn any due away followers at the bed. */
    public static void reconcile(ServerPlayer owner) {
        drainPending(owner);
        syncLinks(owner);
        ServerLevel bedLevel = bedLevel(owner);
        BlockPos bed = owner.getRespawnPosition();
        if (bedLevel == null || bed == null) {
            return; // no bed yet: followers wait
        }
        long dayNow = bedLevel.getDayTime() / 24000L;
        for (FollowerSlot slot : owner.getData(FollowerAttachments.ROSTER).slots()) {
            if (slot.isAway() && PartyRules.returnDue(dayNow, slot.returnDay())) {
                tryBringHome(owner, slot, bedLevel, bed);
            }
        }
    }

    /** Force all away followers home now, ignoring the morning wait (admin/RCON). */
    public static int forceHome(ServerPlayer owner) {
        drainPending(owner);
        ServerLevel bedLevel = bedLevel(owner);
        BlockPos bed = owner.getRespawnPosition();
        if (bedLevel == null || bed == null) {
            return 0;
        }
        int brought = 0;
        for (FollowerSlot slot : owner.getData(FollowerAttachments.ROSTER).slots()) {
            if (slot.isAway() && tryBringHome(owner, slot, bedLevel, bed)) {
                brought++;
            }
        }
        return brought;
    }

    /** Bring one away follower home now, ignoring the morning wait (used by recover). */
    public static boolean bringHomeNow(ServerPlayer owner, UUID id) {
        ServerLevel bedLevel = bedLevel(owner);
        BlockPos bed = owner.getRespawnPosition();
        Optional<FollowerSlot> slot = owner.getData(FollowerAttachments.ROSTER).byId(id);
        return bedLevel != null && bed != null && slot.isPresent() && slot.get().isAway()
                && tryBringHome(owner, slot.get(), bedLevel, bed);
    }

    /** The level the owner's bed is in, or {@code null} if they have no respawn set. */
    private static ServerLevel bedLevel(ServerPlayer owner) {
        ResourceKey<Level> dim = owner.getRespawnDimension();
        return dim == null ? null : owner.server.getLevel(dim);
    }

    private static void drainPending(ServerPlayer owner) {
        var pending = Pending.get(owner.server).drain(owner.getUUID());
        if (pending.isEmpty()) {
            return;
        }
        FollowerRoster roster = owner.getData(FollowerAttachments.ROSTER);
        for (Pending.Entry e : pending) {
            Optional<FollowerSlot> slot = roster.byId(e.followerId());
            if (slot.isPresent() && slot.get().isHome()) {
                roster = roster.withSlot(slot.get().awayUntil(e.returnDay(), e.body()));
            }
        }
        owner.setData(FollowerAttachments.ROSTER, roster);
    }

    /** Live followers carry a copy of their mode and anchor; keep it the roster's. */
    private static void syncLinks(ServerPlayer owner) {
        for (FollowerSlot slot : owner.getData(FollowerAttachments.ROSTER).slots()) {
            if (slot.isHome() && slot.entityUuid().isPresent()) {
                Followers.of(FollowerArchive.findLoaded(owner.server, slot.entityUuid().get()))
                        .ifPresent(f -> Roster.sync(slot, f));
            }
        }
    }

    private static boolean tryBringHome(ServerPlayer owner, FollowerSlot slot, ServerLevel level, BlockPos bed) {
        if (!level.isLoaded(bed) || !level.areEntitiesLoaded(ChunkPos.asLong(bed))) {
            return false; // bed area not loaded yet: wait and retry
        }
        Optional<EntityType<?>> type = EntityType.byString(slot.entityType());
        if (type.isEmpty()) {
            if (MISSING_TYPES.add(slot.entityType())) {
                NewHavenFollowersMod.LOGGER.warn("follower type {} is not registered; {} stays away",
                        slot.entityType(), slot.name());
            }
            return false;
        }
        Entity created = type.get().create(level);
        Follower f = Followers.of(created).orElse(null);
        if (f == null) {
            return false;
        }
        Mob mob = f.mob();
        slot.body().ifPresent(mob::load); // the same animal: UUID, coat, collar, armor
        BlockPos at = bed.above(); // stand on the bed, not inside it
        mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.resetFallDistance();
        mob.clearFire();
        mob.removeAllEffects();
        mob.hurtTime = 0;
        mob.deathTime = 0;
        f.setOwner(owner.getUUID());
        if (!slot.name().isEmpty()) {
            mob.setCustomName(Component.literal(slot.name()));
        }
        // Stays at the bed, resting, so it can't be pulled to an owner mid-fight.
        GlobalPos bedPos = GlobalPos.of(level.dimension(), bed);
        f.link(Optional.of(new FollowerLink(slot.id(), FollowerMode.STAY, Optional.of(bedPos))));
        f.setSitting(true);
        mob.setHealth(ReviveRules.clampReviveHealth(FollowersConfig.REVIVE_HEALTH.get(), mob.getMaxHealth()));
        if (!level.addFreshEntity(mob)) {
            // An entity with this UUID is already loaded: that is the follower.
            // Point the slot at it rather than making a second one.
            Followers.of(level.getEntity(mob.getUUID())).ifPresent(live -> {
                live.link(Optional.of(new FollowerLink(slot.id(), FollowerMode.STAY, Optional.of(bedPos))));
                FollowerGoals.apply(live);
            });
            Roster.markHome(owner, slot.id(), mob.getUUID(), bedPos);
            return true;
        }
        FollowerGoals.apply(f);
        Roster.markHome(owner, slot.id(), mob.getUUID(), bedPos);
        owner.displayClientMessage(Text.cameHome(FollowerNames.of(mob)), false);
        return true;
    }

    private Homecoming() {}
}
