package com.newhaven.hearthfolk.role.shepherd;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.StockTables;
import com.newhaven.hearthfolk.village.DayClock;
import com.newhaven.hearthfolk.village.Village;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The Shepherd's live economy beats (spec §5.2, behaviors §3.4): the effects with
 * a conserved, checkable outcome — real shearing, real cap-gated breeding, and
 * the deposit of banked wool/leather/mutton into the village stores. Kept
 * separate from the pure {@link ShepherdPlan} decision (which routes bands to
 * actions) so each effect GameTest-asserts on its own without pathfinding or
 * scheduling, mirroring {@link com.newhaven.hearthfolk.role.fisher.FishWork}.
 *
 * <p>These are the mechanically real half of the role: shearing calls the vanilla
 * shear state and banks the wool; breeding calls the vanilla
 * {@code spawnChildFromBreeding} — the same offspring path a fed pair takes —
 * only when {@link ShepherdBreeding} clears the cap. The visual walk/hold-item
 * theater rides the driver and vanilla navigation; it moves no conserved state.
 */
public final class ShepherdWork {

    /** Carry this much wool past which an early deposit run fires (behaviors §3.4). */
    public static final int DEPOSIT_THRESHOLD = 6;

    private ShepherdWork() {}

    /** Snapshot a live villager + surveyed flock for the pure {@link ShepherdPlan}. */
    public static ShepherdSnapshot snapshot(Villager villager, ServerLevel level, Season season,
                                            FlockSurvey.Flock flock) {
        DayClock.Band band = DayClock.bandAt(level.getDayTime());
        boolean shearReady = flock.animals().stream()
                .anyMatch(a -> a instanceof Sheep s && s.readyForShearing());
        return new ShepherdSnapshot(season, band, !flock.isEmpty(), shearReady,
                carriedWool(villager), DEPOSIT_THRESHOLD);
    }

    /**
     * Shear the nearest ready sheep in the flock: vanilla shear state set, poof +
     * shear sound emitted, and the wool banked into the villager's own inventory
     * (not dropped on the ground — the shepherd collects it). Returns the wool
     * count banked, or 0 if no sheep was ready.
     */
    public static int shearNearest(Villager villager, FlockSurvey.Flock flock, ServerLevel level) {
        Sheep target = null;
        double best = Double.MAX_VALUE;
        for (Animal a : flock.animals()) {
            if (a instanceof Sheep s && s.readyForShearing()) {
                double d = s.distanceToSqr(villager);
                if (d < best) {
                    best = d;
                    target = s;
                }
            }
        }
        if (target == null) {
            return 0;
        }
        villager.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        target.setSheared(true);
        int wool = 1 + villager.getRandom().nextInt(3); // vanilla shear yield (1–3)
        villager.getInventory().addItem(new ItemStack(woolItemFor(target.getColor()), wool));
        level.sendParticles(ParticleTypes.POOF, target.getX(), target.getY() + 0.5, target.getZ(),
                6, 0.2, 0.2, 0.2, 0.0);
        level.playSound(null, target.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.NEUTRAL, 1.0F, 1.0F);
        return wool;
    }

    /**
     * Attempt one cap-gated breed. Consults {@link ShepherdBreeding} with the live
     * flock count, the village's wheat feed surplus and the season; only if it
     * clears does it pick two ready adults of the same species and run the real
     * vanilla {@code spawnChildFromBreeding}, then decrement {@link
     * ShepherdBreeding#FEED_PER_BREED} wheat from the stores. Returns true if a
     * lamb was actually bred. Never breeds above the cap — the invariant holds
     * because breeding adds exactly one and the gate refuses at {@code count >= cap}.
     */
    public static boolean tryBreed(Villager villager, Village village, FlockSurvey.Flock flock,
                                   ServerLevel level, Season season, int cap) {
        int feed = village.stores().count("minecraft:wheat");
        if (!ShepherdBreeding.canBreed(flock.count(), cap, feed, season)) {
            return false;
        }
        Animal a = null;
        Animal b = null;
        for (Animal candidate : flock.animals()) {
            if (candidate.getAge() != 0 || candidate.isBaby()) {
                continue; // adult, off breeding cooldown only
            }
            if (a == null) {
                a = candidate;
            } else if (candidate.getType() == a.getType()) {
                b = candidate;
                break;
            }
        }
        if (a == null || b == null) {
            return false; // no ready same-species pair right now
        }
        villager.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        a.spawnChildFromBreeding(level, b);
        village.consumeFromStores("minecraft:wheat", ShepherdBreeding.FEED_PER_BREED);
        return true;
    }

    /**
     * Transfer all banked wool/leather/mutton from personal inventory to the
     * village stores (behaviors §3.4 DepositToStores), crediting the ledger.
     * Conserves items: what leaves the inventory equals what the stores gain.
     */
    public static int deposit(Villager villager, Village village) {
        SimpleContainer inv = villager.getInventory();
        Set<String> sellable = sellableIds();
        int deposited = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            String id = itemId(stack);
            if (!sellable.contains(id)) {
                continue;
            }
            int count = stack.getCount();
            village.depositToStores(id, count);
            stack.shrink(count);
            deposited += count;
        }
        return deposited;
    }

    /** Sellable husbandry goods in inventory — the deposit-ready count. */
    public static int carriedWool(Villager villager) {
        SimpleContainer inv = villager.getInventory();
        Set<String> sellable = sellableIds();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && sellable.contains(itemId(stack))) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static Item woolItemFor(DyeColor color) {
        Item item = BuiltInRegistries.ITEM.get(
                ResourceLocation.withDefaultNamespace(color.getName() + "_wool"));
        return item == Items.AIR ? Items.WHITE_WOOL : item;
    }

    private static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /**
     * The Shepherd's deposit-eligible ids, read live from the data-driven stock
     * table (like {@code FishWork}), plus every dyed wool colour — the flock
     * grows whatever fleece it grows, and all of it banks and sells even though
     * the table lists only white as the distribution target.
     */
    private static Set<String> sellableIds() {
        Set<String> ids = new HashSet<>();
        StockTables.sells(RoleInstaller.SHEPHERD.getPath()).entries()
                .forEach(e -> ids.add(e.itemId()));
        for (DyeColor color : DyeColor.values()) {
            ids.add("minecraft:" + color.getName() + "_wool");
        }
        return Set.copyOf(ids);
    }
}
