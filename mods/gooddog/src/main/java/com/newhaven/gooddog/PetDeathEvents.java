package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * A registered non-wolf companion (tracked cat / naturalist bird) never dies — like a
 * Good Dog ({@link RunawayEvents}), when it takes fatal damage the death is canceled, the
 * entity is removed (no body, no drop), and its slot flips to AWAY. It comes home at the
 * owner's bed (or Home Marker) the next morning ({@link Homecoming}). If the owner is
 * offline, the runaway is queued in {@link PetPending} and folded in on their next login.
 *
 * <p>Wolves are handled by {@link RunawayEvents}. Untracked animals die normally.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class PetDeathEvents {

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Wolf) {
            return; // wolves have their own RunawayEvents handler
        }
        if (!(event.getEntity() instanceof TamableAnimal pet)
                || !(pet.level() instanceof ServerLevel level)) {
            return;
        }
        Optional<UUID> petId = pet.getData(ModAttachments.PET_ID);
        if (petId.isEmpty()) {
            return;
        }
        UUID ownerUuid = pet.getOwnerUUID();
        if (ownerUuid == null) {
            return;
        }
        // It's a registered companion: it runs off, it doesn't die.
        event.setCanceled(true);
        long returnDay = PackRules.returnDayFor(level.getDayTime());

        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (owner == null) {
            // Owner offline — queue the runaway for reconciliation on their next login.
            PetPending.get(level.getServer()).enqueue(ownerUuid, petId.get(), returnDay);
        } else {
            markAway(owner, pet, petId.get(), returnDay);
            String key = owner.getRespawnPosition() != null
                    ? "gooddog.pet_ran_away" : "gooddog.pet_ran_away_no_bed";
            owner.displayClientMessage(Component.translatable(key, petLabel(pet))
                    .withStyle(ChatFormatting.GOLD), false);
        }
        level.playSound(null, pet.getX(), pet.getY(), pet.getZ(),
                SoundEvents.FOX_SCREECH, SoundSource.NEUTRAL, 0.6F, 1.3F);
        level.sendParticles(ParticleTypes.POOF,
                pet.getX(), pet.getY() + 0.4, pet.getZ(), 12, 0.3, 0.3, 0.3, 0.02);
        pet.discard();
    }

    /** Flip the owner's slot to AWAY, refreshing its name snapshot. Idempotent. */
    private static void markAway(ServerPlayer owner, TamableAnimal pet, UUID petId, long returnDay) {
        PetRoster roster = owner.getData(ModAttachments.PET_ROSTER);
        Optional<PetSlot> slot = roster.byId(petId);
        if (slot.isEmpty() || slot.get().isAway()) {
            return;
        }
        String name = pet.hasCustomName() ? pet.getCustomName().getString() : slot.get().name();
        owner.setData(ModAttachments.PET_ROSTER,
                roster.withSlot(slot.get().withName(name).awayUntil(returnDay)));
    }

    private static String petLabel(TamableAnimal pet) {
        if (pet.hasCustomName()) {
            return pet.getCustomName().getString();
        }
        return pet instanceof net.minecraft.world.entity.animal.Cat ? "your cat" : "your bird";
    }

    private PetDeathEvents() {}
}
