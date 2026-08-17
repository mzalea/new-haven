package com.newhaven.hearthfolk.resident;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.VillagerRoleState;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * The event fast path of the residents design (§2): deaths and conversions
 * update the roster the moment they happen, so the dawn census (§3) reads
 * fresh truth instead of discovering losses late. Ambient-tier villagers are
 * not in any roster, so these handlers never touch them — they stay
 * vanilla-mortal.
 *
 * <p>Conversion tracking is the fallback the design's UUID spike anticipated:
 * vanilla {@code Mob#convertTo} gives the converted mob a fresh UUID, so the
 * roster follows the entity across zombification and cure by relinking on
 * {@link LivingConversionEvent.Post} rather than trusting UUID persistence.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class ResidentEvents {

    private ResidentEvents() {}

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Villager) && !(entity instanceof ZombieVillager)) {
            return;
        }
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        VillageRegistry registry = VillageRegistry.get(level);
        findRostered(registry, entity.getUUID()).ifPresent(hit -> {
            // Foundation only (design §2): the cause is recorded for a later
            // consequence layer, unused in v1.
            String cause = event.getSource().type().msgId();
            hit.village().roster().put(hit.resident().markDeceased(cause));
            registry.setDirty();
        });
    }

    @SubscribeEvent
    public static void onConversion(LivingConversionEvent.Post event) {
        LivingEntity original = event.getEntity();
        LivingEntity outcome = event.getOutcome();
        if (!(outcome.level() instanceof ServerLevel level)) {
            return;
        }
        if (original instanceof Villager && outcome instanceof ZombieVillager) {
            onZombified(level, original.getUUID(), outcome.getUUID());
        } else if (original instanceof ZombieVillager && outcome instanceof Villager cured) {
            onCured(level, original.getUUID(), cured);
        }
    }

    /** A rostered villager was zombified: track the zombie, wait for the cure. */
    private static void onZombified(ServerLevel level, UUID villagerUuid, UUID zombieUuid) {
        VillageRegistry registry = VillageRegistry.get(level);
        findRostered(registry, villagerUuid).ifPresent(hit -> {
            hit.village().roster().put(hit.resident().markZombified(zombieUuid));
            registry.setDirty();
        });
    }

    /**
     * A tracked zombie was cured: relink the entry to the cured entity and
     * re-bind its attachment. The cured villager's join event may have run
     * before this (and enrolled it as a brand-new resident, since the roster
     * still pointed at the zombie's UUID) — that duplicate is merged away here
     * so the cure never double-respawns.
     */
    private static void onCured(ServerLevel level, UUID zombieUuid, Villager cured) {
        VillageRegistry registry = VillageRegistry.get(level);
        findRostered(registry, zombieUuid).ifPresent(hit -> {
            ResidentRoster roster = hit.village().roster();
            roster.byEntity(cured.getUUID())
                    .filter(dup -> !dup.residentId().equals(hit.resident().residentId()))
                    .ifPresent(dup -> roster.remove(dup.residentId()));
            Resident relinked = hit.resident().cured(cured.getUUID());
            roster.put(relinked);
            VillagerRoleState state = cured.getData(HearthfolkAttachments.ROLE_STATE);
            cured.setData(HearthfolkAttachments.ROLE_STATE,
                    state.withResident(relinked.residentId(), relinked.generation()));
            registry.setDirty();
        });
    }

    private record RosterHit(Village village, Resident resident) {}

    private static Optional<RosterHit> findRostered(VillageRegistry registry, UUID entityUuid) {
        for (Village village : registry.all()) {
            Optional<Resident> resident = village.roster().byEntity(entityUuid);
            if (resident.isPresent()) {
                return Optional.of(new RosterHit(village, resident.get()));
            }
        }
        return Optional.empty();
    }
}
