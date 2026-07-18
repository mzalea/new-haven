package com.newhaven.gooddog;

import com.newhaven.gooddog.skills.SkillGoalManager;
import java.util.Set;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class XpEvents {

    private static final String FEED_COOLDOWN = "feed";

    private static final Set<Item> COOKED_MEATS = Set.of(
            Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_CHICKEN,
            Items.COOKED_MUTTON, Items.COOKED_RABBIT,
            Items.COOKED_COD, Items.COOKED_SALMON);

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(victim instanceof Enemy)) {
            return;
        }
        Entity killer = event.getSource().getEntity();
        if (killer instanceof Wolf dog && dog.isTame()) {
            DogCare.earn(dog, CareMath.Source.ACTIVITY, GoodDogConfig.DOG_KILL_XP.get());
        } else if (killer instanceof Player player) {
            int radius = GoodDogConfig.OWNER_KILL_RADIUS.get();
            for (Wolf dog : player.level().getEntitiesOfClass(Wolf.class,
                    player.getBoundingBox().inflate(radius),
                    w -> w.isTame() && w.isOwnedBy(player))) {
                DogCare.earn(dog, CareMath.Source.ACTIVITY, GoodDogConfig.OWNER_KILL_XP.get());
            }
        }
    }

    @SubscribeEvent
    public static void onFeed(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND
                || event.getLevel().isClientSide
                || !(event.getTarget() instanceof Wolf dog)
                || !dog.isTame() || !dog.isOwnedBy(event.getEntity())
                || !COOKED_MEATS.contains(event.getItemStack().getItem())) {
            return;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        long now = dog.level().getGameTime();
        if (t.onCooldown(FEED_COOLDOWN, now)) {
            return;
        }
        long expires = now + GoodDogConfig.FEED_COOLDOWN_SECONDS.get() * 20L;
        dog.setData(ModAttachments.DOG_TRAINING,
                t.withCooldown(FEED_COOLDOWN, expires).withLastFedTime(now));
        DogCare.earn(dog, CareMath.Source.MEAL, GoodDogConfig.FEED_XP.get());
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof Wolf dog) {
            SkillGoalManager.sync(dog);
        }
    }
}
