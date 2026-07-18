package com.newhaven.gooddog.working;

import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.signals.DogSignal;
import com.newhaven.gooddog.signals.DogSignals;
import com.newhaven.gooddog.skills.DogWork;
import com.newhaven.gooddog.skills.Skills;
import com.newhaven.gooddog.trail.Lead;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * W1 Fetch (§5): the dog retrieves a dropped item entity and returns it to the
 * owner's inventory. Works in passive mode. Validated entry: {@link #start} or
 * {@link #fetchNearest}; both call the same path. No new loot: the dog only
 * recovers what already exists as a dropped entity.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class Fetch {

    private static final int TICK_INTERVAL = 10;
    private static final double PICK_DISTANCE = 1.8;

    private static final Map<Wolf, ItemEntity> FETCHING = new WeakHashMap<>();

    public enum Result { STARTED, NOT_TRAINED, NO_ITEM, ALREADY_FETCHING }

    /** The one validated send path; called by the interaction and the command. */
    public static Result start(Wolf dog, ItemEntity item) {
        if (!dog.getData(ModAttachments.DOG_TRAINING).hasSkill(Skills.FETCH)) {
            return Result.NOT_TRAINED;
        }
        synchronized (FETCHING) {
            if (FETCHING.containsKey(dog)) {
                return Result.ALREADY_FETCHING;
            }
            FETCHING.put(dog, item);
        }
        DogWork.claim(dog, TICK_INTERVAL * 2);
        Lead.legTo(dog, item.position(), GoodDogConfig.FETCH_RETURN_SPEED.get());
        GoodDogMod.LOGGER.info("{} fetches {}", dog.getName().getString(),
                item.getItem().getHoverName().getString());
        return Result.STARTED;
    }

    /** Nearest dropped item in fetch radius — the RCON/one-click path. */
    public static Result fetchNearest(Wolf dog) {
        if (!dog.getData(ModAttachments.DOG_TRAINING).hasSkill(Skills.FETCH)) {
            return Result.NOT_TRAINED;
        }
        int radius = GoodDogConfig.FETCH_RADIUS.get();
        List<ItemEntity> candidates = dog.level().getEntitiesOfClass(ItemEntity.class,
                new AABB(dog.blockPosition()).inflate(radius),
                e -> e.isAlive() && !e.hasPickUpDelay());
        if (candidates.isEmpty()) {
            return Result.NO_ITEM;
        }
        candidates.sort((a, b) -> Double.compare(a.distanceToSqr(dog), b.distanceToSqr(dog)));
        return start(dog, candidates.get(0));
    }

    public static boolean cancel(Wolf dog) {
        synchronized (FETCHING) {
            if (FETCHING.remove(dog) != null) {
                dog.getNavigation().stop();
                return true;
            }
            return false;
        }
    }

    public static ItemEntity fetching(Wolf dog) {
        synchronized (FETCHING) {
            return FETCHING.get(dog);
        }
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide
                || dog.tickCount % TICK_INTERVAL != 0) {
            return;
        }
        ItemEntity item;
        synchronized (FETCHING) {
            item = FETCHING.get(dog);
        }
        if (item == null) {
            return;
        }
        if (!item.isAlive()) {
            cancel(dog);
            GoodDogMod.LOGGER.info("{} lost the fetch target (item gone)", dog.getName().getString());
            return;
        }
        DogWork.claim(dog, TICK_INTERVAL * 2);
        if (dog.position().distanceTo(item.position()) <= PICK_DISTANCE) {
            deliver(dog, item);
        } else if (dog.getNavigation().isDone()) {
            Lead.legTo(dog, item.position(), GoodDogConfig.FETCH_RETURN_SPEED.get());
        }
    }

    private static void deliver(Wolf dog, ItemEntity item) {
        ItemStack stack = item.getItem().copy();
        item.discard();
        cancel(dog);
        if (dog.getOwner() instanceof Player owner && owner.level() == dog.level()) {
            if (!owner.getInventory().add(stack)) {
                dropNear(dog, stack);
            }
        } else {
            dropNear(dog, stack);
        }
        DogSignals.emit(dog, DogSignal.FOUND, "fetch delivered");
        GoodDogMod.LOGGER.info("{} fetched and delivered {}",
                dog.getName().getString(), stack.getHoverName().getString());
    }

    private static void dropNear(Wolf dog, ItemStack stack) {
        ItemEntity drop = new ItemEntity(dog.level(), dog.getX(), dog.getY(), dog.getZ(), stack);
        drop.setDefaultPickUpDelay();
        dog.level().addFreshEntity(drop);
    }

    private Fetch() {}
}
