package com.newhaven.gooddog;

import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Brings away dogs home and reconciles offline pet deaths on login. A dog's default home
 * is the owner's bed (respawn point); a Home Marker sets an explicit {@link DogSlot#home()},
 * which takes priority over the bed for the spawn position. On a throttled server tick (and
 * on login) each online owner's roster is reconciled: offline-death runaways are folded in
 * from {@link PackPending}, offline non-wolf pet deaths are cleared from {@link PetPending},
 * then any AWAY dog whose morning has come re-spawns at the owner's stored home (or bed,
 * as fallback) — frail, at one heart, to be fed back up.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class Homecoming {

    /** ~5 s between homecoming sweeps. */
    private static final int CHECK_INTERVAL = 100;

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

    /** Fold in offline-death pendings, then spawn any due away dogs at their stored home or bed. */
    public static void reconcile(ServerPlayer owner) {
        drainPending(owner);
        drainPetPending(owner);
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
        for (PetSlot slot : owner.getData(ModAttachments.PET_ROSTER).slots()) {
            if (slot.isAway() && PackRules.returnDue(dayNow, slot.returnDay())) {
                tryBringPetHome(owner, slot, bedLevel, bed);
            }
        }
    }

    /** Force all away dogs home now, ignoring the morning wait (admin/RCON). */
    public static int forceHome(ServerPlayer owner) {
        drainPending(owner);
        drainPetPending(owner);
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
        for (PetSlot slot : owner.getData(ModAttachments.PET_ROSTER).slots()) {
            if (slot.isAway() && tryBringPetHome(owner, slot, bedLevel, bed)) {
                brought++;
            }
        }
        return brought;
    }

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
                roster = roster.withSlot(slot.get().awayUntil(e.returnDay()));
            }
        }
        owner.setData(ModAttachments.DOG_ROSTER, roster);
    }

    private static void drainPetPending(ServerPlayer owner) {
        var pending = PetPending.get(owner.server).drain(owner.getUUID());
        if (pending.isEmpty()) {
            return;
        }
        PetRoster roster = owner.getData(ModAttachments.PET_ROSTER);
        for (PetPending.Entry e : pending) {
            Optional<PetSlot> slot = roster.byId(e.petId());
            if (slot.isPresent() && slot.get().isHome()) {
                roster = roster.withSlot(slot.get().awayUntil(e.returnDay()));
            }
        }
        owner.setData(ModAttachments.PET_ROSTER, roster);
    }

    private static boolean tryBringHome(ServerPlayer owner, DogSlot slot, ServerLevel bedLevel, BlockPos bed) {
        // Use the stored Home Marker position if set; fall back to the owner's bed.
        ServerLevel spawnLevel = bedLevel;
        BlockPos spawnAt = bed;
        if (slot.home().isPresent()) {
            GlobalPos gp = slot.home().get();
            ServerLevel homeLevel = owner.server.getLevel(gp.dimension());
            if (homeLevel != null) {
                spawnLevel = homeLevel;
                spawnAt = gp.pos();
            }
        }
        if (!spawnLevel.isLoaded(spawnAt)) {
            return false; // target area not loaded yet — wait and retry
        }
        Wolf dog = EntityType.WOLF.create(spawnLevel);
        if (dog == null) {
            return false;
        }
        BlockPos at = spawnAt.above(); // stand on the surface, not inside it
        dog.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
        dog.setTame(true, true);
        dog.setOwnerUUID(owner.getUUID());
        if (!slot.name().isEmpty()) {
            dog.setCustomName(Component.literal(slot.name()));
        }
        dog.setData(ModAttachments.DOG_ID, Optional.of(slot.dogId()));
        dog.setPersistenceRequired();
        if (!spawnLevel.addFreshEntity(dog)) return false;
        dog.setHealth(ReviveRules.clampReviveHealth(
                GoodDogConfig.REVIVE_HEALTH.get(), dog.getMaxHealth()));
        PackRoster.markHome(owner, slot.dogId(), dog.getUUID());
        DogSlot returned = owner.getData(ModAttachments.DOG_ROSTER).byId(slot.dogId()).orElseThrow();
        dog.setOrderedToSit(!returned.active());
        owner.displayClientMessage(Component.translatable("gooddog.came_home", DogNames.of(dog))
                .withStyle(ChatFormatting.GREEN), false);
        return true;
    }

    /** Respawn an AWAY non-wolf companion at its Home Marker (or the owner's bed). */
    private static boolean tryBringPetHome(ServerPlayer owner, PetSlot slot,
                                           ServerLevel bedLevel, BlockPos bed) {
        ServerLevel spawnLevel = bedLevel;
        BlockPos spawnAt = bed;
        if (slot.home().isPresent()) {
            GlobalPos gp = slot.home().get();
            ServerLevel homeLevel = owner.server.getLevel(gp.dimension());
            if (homeLevel != null) {
                spawnLevel = homeLevel;
                spawnAt = gp.pos();
            }
        }
        if (!spawnLevel.isLoaded(spawnAt)) {
            return false; // target area not loaded yet — wait and retry
        }
        ResourceLocation typeId = ResourceLocation.tryParse(slot.entityType());
        EntityType<?> type = typeId == null
                ? null : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                        .getOptional(typeId).orElse(null);
        if (type == null) {
            return false; // unknown/removed mod entity — leave the slot AWAY
        }
        Entity created = type.create(spawnLevel);
        if (!(created instanceof TamableAnimal pet)) {
            if (created != null) {
                created.discard();
            }
            return false;
        }
        BlockPos at = spawnAt.above();
        pet.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
        pet.setTame(true, true);
        pet.setOwnerUUID(owner.getUUID());
        if (!slot.name().isEmpty()) {
            pet.setCustomName(Component.literal(slot.name()));
        }
        pet.setData(ModAttachments.PET_ID, Optional.of(slot.petId()));
        pet.setPersistenceRequired();
        if (!spawnLevel.addFreshEntity(pet)) {
            return false;
        }
        pet.setHealth(ReviveRules.clampReviveHealth(
                GoodDogConfig.REVIVE_HEALTH.get(), pet.getMaxHealth()));

        // Re-check the active-follower cap; park if full.
        PetRoster pets = owner.getData(ModAttachments.PET_ROSTER);
        long activeDogs = owner.getData(ModAttachments.DOG_ROSTER).countActive();
        boolean active = PetCapRules.canActivate(
                (int) activeDogs, pets.countActive(), GoodDogConfig.MAX_DOGS.get());
        PetSlot returned = slot.cameHome(pet.getUUID());
        owner.setData(ModAttachments.PET_ROSTER,
                pets.withSlot(active ? returned : returned.parked()));
        pet.setOrderedToSit(!active);
        owner.displayClientMessage(Component.translatable("gooddog.pet_came_home", petLabel(pet, slot))
                .withStyle(ChatFormatting.GREEN), false);
        return true;
    }

    private static String petLabel(TamableAnimal pet, PetSlot slot) {
        if (!slot.name().isEmpty()) {
            return slot.name();
        }
        return pet instanceof net.minecraft.world.entity.animal.Cat ? "your cat" : "your bird";
    }

    private Homecoming() {}
}
