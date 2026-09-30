package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Brings away dogs home. A Good Dog's home is simply its owner's bed — their
 * respawn point — so there's nothing to set by hand and nothing to abuse. On a
 * throttled server tick (and on login) each online owner's roster is reconciled:
 * offline-death runaways are folded in from {@link PackPending}, then any AWAY
 * dog whose morning has come re-spawns at the owner's bed — the same wolf, loaded
 * back from the data saved as it ran off ({@link DogSlot#body}) — sitting, frail, at one heart,
 * to be fed back up — as soon as that bed's chunk is loaded. No bed yet (or the
 * bed not loaded) → it simply waits and is retried next tick, so it turns up on
 * the first morning after the owner has a bed and is near it.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class Homecoming {

    /** 1 s between homecoming sweeps, the same cadence as the calendar's dawn line. */
    private static final int CHECK_INTERVAL = 20;

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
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

    /** Fold in offline-death pendings, then spawn any due away dogs at the owner's bed. */
    public static void reconcile(ServerPlayer owner) {
        drainPending(owner);
        ServerLevel bedLevel = bedLevel(owner);
        BlockPos bed = owner.getRespawnPosition();
        if (bedLevel == null || bed == null) {
            return; // no bed yet — dogs wait
        }
        long dayNow = bedLevel.getDayTime() / 24000L;
        for (DogSlot slot : owner.getData(ModAttachments.DOG_ROSTER).slots()) {
            if (slot.isAway() && PackRules.returnDue(dayNow, slot.returnDay())) {
                tryBringHome(owner, slot, bedLevel, bed);
            }
        }
    }

    /** Force all away dogs home now, ignoring the morning wait (admin/RCON). */
    public static int forceHome(ServerPlayer owner) {
        drainPending(owner);
        ServerLevel bedLevel = bedLevel(owner);
        BlockPos bed = owner.getRespawnPosition();
        if (bedLevel == null || bed == null) {
            return 0;
        }
        int brought = 0;
        for (DogSlot slot : owner.getData(ModAttachments.DOG_ROSTER).slots()) {
            if (slot.isAway() && tryBringHome(owner, slot, bedLevel, bed)) {
                brought++;
            }
        }
        return brought;
    }

    /** Bring one away dog home now, ignoring the morning wait (used by recover). */
    public static boolean bringHomeNow(ServerPlayer owner, UUID dogId) {
        ServerLevel bedLevel = bedLevel(owner);
        BlockPos bed = owner.getRespawnPosition();
        Optional<DogSlot> slot = owner.getData(ModAttachments.DOG_ROSTER).byId(dogId);
        return bedLevel != null && bed != null && slot.isPresent() && slot.get().isAway()
                && tryBringHome(owner, slot.get(), bedLevel, bed);
    }

    /** The level the owner's bed is in, or {@code null} if they have no respawn set. */
    private static ServerLevel bedLevel(ServerPlayer owner) {
        ResourceKey<Level> dim = owner.getRespawnDimension();
        return dim == null ? null : owner.server.getLevel(dim);
    }

    private static void drainPending(ServerPlayer owner) {
        var pending = PackPending.get(owner.server).drain(owner.getUUID());
        if (pending.isEmpty()) {
            return;
        }
        DogRoster roster = owner.getData(ModAttachments.DOG_ROSTER);
        for (PackPending.Entry e : pending) {
            Optional<DogSlot> slot = roster.byId(e.dogId());
            if (slot.isPresent() && slot.get().isHome()) {
                roster = roster.withSlot(slot.get().awayUntil(e.returnDay(), e.body()));
            }
        }
        owner.setData(ModAttachments.DOG_ROSTER, roster);
    }

    private static boolean tryBringHome(ServerPlayer owner, DogSlot slot, ServerLevel level, BlockPos bed) {
        if (!level.isLoaded(bed) || !level.areEntitiesLoaded(ChunkPos.asLong(bed))) {
            return false; // bed area not loaded yet — wait and retry
        }
        Wolf dog = EntityType.WOLF.create(level);
        if (dog == null) {
            return false;
        }
        slot.body().ifPresent(dog::load); // the same wolf: UUID, coat, collar, armor
        BlockPos at = bed.above(); // stand on the bed, not inside it
        dog.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
        dog.setDeltaMovement(Vec3.ZERO);
        dog.resetFallDistance();
        dog.clearFire();
        dog.removeAllEffects();
        dog.hurtTime = 0;
        dog.deathTime = 0;
        dog.setTame(true, true);
        dog.setOwnerUUID(owner.getUUID());
        // Sitting, so it waits at the bed instead of teleporting to its owner.
        dog.setOrderedToSit(true);
        dog.setInSittingPose(true);
        if (!slot.name().isEmpty()) {
            dog.setCustomName(Component.literal(slot.name()));
        }
        dog.setData(ModAttachments.DOG_ID, Optional.of(slot.dogId()));
        dog.setHealth(ReviveRules.clampReviveHealth(
                GoodDogConfig.REVIVE_HEALTH.get(), dog.getMaxHealth()));
        if (!level.addFreshEntity(dog)) {
            // A wolf with this UUID is already loaded: that is the dog. Point the
            // slot at it rather than making a second one.
            PackRoster.markHome(owner, slot.dogId(), dog.getUUID());
            return true;
        }
        PackRoster.markHome(owner, slot.dogId(), dog.getUUID());
        owner.displayClientMessage(Component.translatable("gooddog.came_home", DogNames.of(dog))
                .withStyle(ChatFormatting.GREEN), false);
        return true;
    }

    private Homecoming() {}
}
