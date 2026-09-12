package com.newhaven.gooddog;

import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.TamableAnimal;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** NBT loads bypass the sit setter. Reconcile loaded entities without pruning unloaded slots. */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class RosterSyncEvents {
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof TamableAnimal pet && !event.getLevel().isClientSide()) {
            reconcile(pet);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer owner)) return;
        var loaded = new ArrayList<TamableAnimal>();
        for (ServerLevel level : owner.server.getAllLevels()) {
            for (var entity : level.getAllEntities()) {
                if (entity instanceof TamableAnimal pet && owner.getUUID().equals(pet.getOwnerUUID())) {
                    loaded.add(pet);
                }
            }
        }
        // Release sitting slots first, then reconcile standing pets in a stable order.
        loaded.sort(Comparator.comparing((TamableAnimal p) -> !p.isOrderedToSit())
                .thenComparing(TamableAnimal::getUUID));
        loaded.forEach(RosterSyncEvents::reconcile);
    }

    private static void reconcile(TamableAnimal pet) {
        if (!pet.isTame() || SitSyncEvents.owner(pet) == null) return;
        if (!SitSyncEvents.allowOrder(pet, pet.isOrderedToSit())) pet.setOrderedToSit(true);
    }

    private RosterSyncEvents() {}
}
