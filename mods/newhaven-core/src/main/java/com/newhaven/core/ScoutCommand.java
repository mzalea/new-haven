package com.newhaven.core;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /scout} sends the owner's trained bird ahead; {@code /scout recall} stands it down. A command, not
 * a right-click, because Naturalist perches a tamed bird on the owner's head — there is nothing in the world
 * to click. Picks the bird riding you, else the nearest you own within {@link #FIND_RADIUS}, unsits and
 * launches it, then arms a window in {@link BirdScoutRegistry}. Level 0; any player, own bird only.
 */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class ScoutCommand {

    private static final double FIND_RADIUS = 16.0;

    private ScoutCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("scout")
                .executes(ScoutCommand::deploy)
                .then(Commands.literal("recall").executes(ScoutCommand::recall)));
    }

    private static int deploy(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getPlayerOrException();
        if (!NewHavenCoreConfig.BIRD_SCOUT_ENABLED.get()) {
            source.sendFailure(Component.literal("Bird scouting is disabled."));
            return 0;
        }
        TamableAnimal bird = findScoutBird(player);
        if (bird == null) {
            source.sendFailure(Component.literal("No trained bird nearby to send ahead."));
            return 0;
        }
        if (bird.getVehicle() == player) {
            bird.stopRiding(); // launch it off your head
        }
        bird.setOrderedToSit(false); // a sitting bird would never leave — stand it up so it can fly
        // Nudge it forward in your look direction so it separates and reads as "sent ahead".
        Vec3 look = player.getLookAngle();
        bird.setDeltaMovement(look.x * 0.6, 0.3, look.z * 0.6);
        bird.hasImpulse = true;

        long until = bird.level().getGameTime()
                + NewHavenCoreConfig.BIRD_SCOUT_DEPLOY_DURATION_TICKS.get();
        BirdScoutRegistry.deploy(bird.getUUID(), player.getUUID(), until);
        source.sendSuccess(() -> Component.literal("Scout sent ahead. Watching for threats."), false);
        return 1;
    }

    private static int recall(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getPlayerOrException();
        BirdScoutRegistry.clearOwner(player.getUUID());
        source.sendSuccess(() -> Component.literal("Scout stood down."), false);
        return 1;
    }

    /** Your own tamed {@code naturalist:bird}: prefer the one riding you, else the nearest within range. */
    private static TamableAnimal findScoutBird(ServerPlayer player) {
        for (Entity passenger : player.getPassengers()) {
            if (isOwnedScoutBird(passenger, player)) {
                return (TamableAnimal) passenger;
            }
        }
        // Nearest owned bird within a true radius (the AABB is only a cheap pre-filter). The query is on
        // the player's own level, so a match is inherently in the same dimension.
        double radiusSq = FIND_RADIUS * FIND_RADIUS;
        AABB box = player.getBoundingBox().inflate(FIND_RADIUS);
        Mob nearest = null;
        double bestSq = radiusSq;
        for (Mob mob : player.level().getEntitiesOfClass(Mob.class, box,
                m -> isOwnedScoutBird(m, player))) {
            double d = mob.distanceToSqr(player);
            if (d <= bestSq) {
                bestSq = d;
                nearest = mob;
            }
        }
        return (TamableAnimal) nearest;
    }

    private static boolean isOwnedScoutBird(Entity entity, ServerPlayer player) {
        return entity instanceof TamableAnimal bird
                && bird.isTame()
                && bird.isOwnedBy(player)
                && BirdScoutEvents.BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(bird.getType()));
    }
}
