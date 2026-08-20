package com.newhaven.gooddog;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Op-only admin/debug commands: /gooddog register|forget|home|info|list|revive.
 * In normal play, players register dogs and set homes by sneak-right-clicking
 * them ({@link GoodDogInteractions}); these commands drive the same paths for
 * admins and headless/RCON testing.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class GoodDogCommands {

    private static final SimpleCommandExceptionType NOT_A_DOG =
            new SimpleCommandExceptionType(Component.literal("Target is not a tamed wolf"));
    private static final SimpleCommandExceptionType NOT_A_COLLAR =
            new SimpleCommandExceptionType(Component.literal("Target is not a keepsake collar item"));

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("gooddog")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("register")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::register)))
                .then(Commands.literal("forget")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::forget)))
                .then(Commands.literal("home")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::home)))
                .then(Commands.literal("info")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::info)))
                .then(Commands.literal("list").executes(GoodDogCommands::list))
                .then(Commands.literal("revive")
                        .then(Commands.argument("collar", EntityArgument.entity())
                                .executes(GoodDogCommands::revive))));
    }

    private static Wolf getDog(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (EntityArgument.getEntity(ctx, "dog") instanceof Wolf wolf && wolf.isTame()) {
            return wolf;
        }
        throw NOT_A_DOG.create();
    }

    static String infoLine(Wolf dog) {
        DogState s = dog.getData(ModAttachments.DOG_STATE);
        String home = s.home().map(p -> p.getX() + "," + p.getY() + "," + p.getZ()).orElse("none");
        return String.format("%s — registered=%b home=%s health=%.0f/%.0f",
                dog.getName().getString(), s.registered(), home,
                dog.getHealth(), dog.getMaxHealth());
    }

    private static int register(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        PackRoster.Result r = PackRoster.register(dog);
        switch (r) {
            case REGISTERED_OK -> ctx.getSource().sendSuccess(() -> Component.literal(
                    "Registered " + dog.getName().getString() + " — home set here"), true);
            case ALREADY_REGISTERED -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already registered"));
            default -> { }
        }
        return r == PackRoster.Result.REGISTERED_OK ? 1 : 0;
    }

    private static int forget(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        PackRoster.Result r = PackRoster.forget(dog);
        switch (r) {
            case FORGOTTEN_OK -> ctx.getSource().sendSuccess(() -> Component.literal(
                    "Forgot " + dog.getName().getString()), true);
            case NOT_REGISTERED -> ctx.getSource().sendFailure(
                    Component.literal("Dog is not registered"));
            default -> { }
        }
        return r == PackRoster.Result.FORGOTTEN_OK ? 1 : 0;
    }

    private static int home(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        if (PackRoster.setHome(dog)) {
            BlockPos p = dog.blockPosition();
            ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + "'s home set to "
                            + p.getX() + "," + p.getY() + "," + p.getZ()), true);
            return 1;
        }
        ctx.getSource().sendFailure(Component.literal("Dog is not registered — register it first"));
        return 0;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        ctx.getSource().sendSuccess(() -> Component.literal(infoLine(dog)), false);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        if (!(src.getLevel() instanceof ServerLevel level) || src.getEntity() == null) {
            src.sendFailure(Component.literal("Run as a player"));
            return 0;
        }
        List<? extends Wolf> dogs = PackRoster.dogsOf(level, src.getEntity().getUUID());
        if (dogs.isEmpty()) {
            src.sendSuccess(() -> Component.literal("No registered dogs loaded nearby"), false);
            return 0;
        }
        src.sendSuccess(() -> Component.literal(dogs.size() + " registered dog(s):"), false);
        for (Wolf dog : dogs) {
            src.sendSuccess(() -> Component.literal("  " + infoLine(dog)), false);
        }
        return dogs.size();
    }

    private static int revive(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (!(EntityArgument.getEntity(ctx, "collar") instanceof ItemEntity item)
                || !item.getItem().has(ModComponents.KEEPSAKE.get())) {
            throw NOT_A_COLLAR.create();
        }
        if (!(ctx.getSource().getLevel() instanceof ServerLevel level)) {
            return 0;
        }
        var revived = Revival.revive(level, item.getItem(), item.position());
        if (revived.isEmpty()) {
            throw NOT_A_COLLAR.create();
        }
        Wolf dog = revived.get();
        item.discard();
        ctx.getSource().sendSuccess(() -> Component.literal("Revived " + infoLine(dog)), true);
        return 1;
    }

    private GoodDogCommands() {}
}
