package com.newhaven.followers;

import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.AnimalTameEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * How an animal becomes a follower. Wolves, cats and parrots fire
 * {@link AnimalTameEvent} and join on the spot. Horses (tamed by riding) and
 * Naturalist's hedgehog (tamed by food) never fire it, and bred young and animals
 * tamed before this mod have no event at all, so a sweep every two seconds adopts
 * any eligible tamed animal near its online owner that isn't linked yet.
 */
@EventBusSubscriber(modid = NewHavenFollowersMod.MOD_ID)
public final class TameEvents {

    private static final int SWEEP_INTERVAL = 40;
    private static final double SWEEP_RANGE = 32.0;

    @SubscribeEvent
    public static void onTame(AnimalTameEvent event) {
        if (event.getTamer() instanceof ServerPlayer owner) {
            Followers.of(event.getAnimal()).ifPresent(f -> Roster.register(owner, f));
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % SWEEP_INTERVAL != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator()) {
                continue;
            }
            List<Mob> nearby = player.serverLevel().getEntitiesOfClass(Mob.class,
                    player.getBoundingBox().inflate(SWEEP_RANGE),
                    m -> m.getType().is(FollowerTags.PARTY_MEMBERS)
                            && m.getData(FollowerAttachments.LINK).isEmpty());
            for (Mob mob : nearby) {
                Followers.of(mob)
                        .filter(f -> f.isTamed() && f.isOwnedBy(player))
                        .ifPresent(f -> Roster.register(player, f));
            }
        }
    }

    private TameEvents() {}
}
