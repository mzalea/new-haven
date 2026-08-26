package com.newhaven.core;

import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Invisible, automatic player-ownership claiming for wildlife. Sets the durable
 * {@link NewHavenCoreAttachments#ANIMAL_CLAIMED} marker off signals a player generates just by
 * playing, so a wildlife-tuning purge ({@link RepopCalibrationCommands#clearWild}) spares stock the
 * player clearly owns — without the player ever seeing a "claim" or running a command.
 *
 * <p>Two signals, both high-precision:
 * <ul>
 *   <li><b>Direct interaction</b> — any right-click on a land animal (feeding, breeding, leashing,
 *       name-tagging, saddling, mounting, milking, shearing) stamps the claim. This durably captures
 *       the exact gap {@link RepopCalibrationCommands#isWild}'s live heuristics miss: a fed/bred herd
 *       that was never named or leashed reads as wild until now.</li>
 *   <li><b>Birth</b> — offspring of a bred pair inherit the claim, so a herd that grows on its own
 *       stays protected without the player re-touching every animal.</li>
 * </ul>
 *
 * <p>The bias is deliberately toward claiming: a false positive (a wild animal a player brushed
 * against surviving a purge) is harmless, while a false negative (purging someone's cow) is not. Only
 * the {@code CREATURE} category is claimed — exactly the set a purge would remove — so interacting
 * with boats, item frames, and the like never stamps anything. Always on and cheap: one deduped
 * attachment write per first interaction; it is protective infrastructure, so it runs independently
 * of whether repopulation is enabled, letting claims accumulate before any purge is ever run.
 */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class AnimalOwnershipEvents {

    private AnimalOwnershipEvents() {}

    /** Any direct interaction with a land animal is an ownership signal — durably claim it. */
    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (event.getTarget() instanceof Mob mob) {
            claim(mob);
        }
    }

    /** A baby born from breeding inherits the claim — its parents were fed, so it is player stock. */
    @SubscribeEvent
    public static void onBabySpawn(BabyEntitySpawnEvent event) {
        AgeableMob child = event.getChild();
        if (child != null && !child.level().isClientSide()) {
            claim(child);
        }
    }

    /** Stamp the durable ownership marker on a land animal; deduped so repeat interactions no-op. */
    static void claim(Mob mob) {
        if (mob.getType().getCategory() == MobCategory.CREATURE
                && !mob.getData(NewHavenCoreAttachments.ANIMAL_CLAIMED)) {
            mob.setData(NewHavenCoreAttachments.ANIMAL_CLAIMED, true);
        }
    }
}
