package com.newhaven.core;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.newhaven.gooddog.HomeMarkerInteractions;
import com.newhaven.gooddog.ModAttachments;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Admin-only fallback for the bird scout. Players use the Pet Whistle item ({@code gooddog:pet_whistle})
 * instead; {@code /scout} deploy is now op-level. {@code /scout recall} (admin) stands any bird down.
 */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class ScoutCommand {

    private static final double FIND_RADIUS = 16.0;

    private ScoutCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("scout")
                .requires(source -> source.hasPermission(2))
                .executes(ScoutCommand::deploy)
                .then(Commands.literal("recall")
                        .requires(source -> source.hasPermission(2))
                        .executes(ScoutCommand::recall)));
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
            source.sendFailure(Component.literal("No trained bird nearby to call."));
            return 0;
        }
        if (bird.getData(ModAttachments.PET_ID).isEmpty()) {
            HomeMarkerInteractions.adoptPet(player, bird);
        }
        bird.setOrderedToSit(false); // the shared registered-pet boundary enforces the cap
        if (bird.isOrderedToSit()) return 0;
        bird.stopRiding();

        long until = bird.level().getGameTime()
                + NewHavenCoreConfig.BIRD_SCOUT_DEPLOY_DURATION_TICKS.get();
        BirdScoutRegistry.deploy(bird.getUUID(), player.getUUID(), until);
        source.sendSuccess(() -> Component.literal("Scout called. Watching for threats."), false);
        return 1;
    }

    private static int recall(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getPlayerOrException();
        BirdScoutRegistry.clearOwner(player.getUUID());
        for (var level : player.server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof TamableAnimal bird && bird.isTame()
                        && player.getUUID().equals(bird.getOwnerUUID())
                        && BirdScoutEvents.BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(bird.getType()))) {
                    bird.stopRiding();
                    bird.setOrderedToSit(true);
                    bird.getNavigation().stop();
                    bird.setTarget(null);
                }
            }
        }
        source.sendSuccess(() -> Component.literal("Loaded scouts parked."), false);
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
