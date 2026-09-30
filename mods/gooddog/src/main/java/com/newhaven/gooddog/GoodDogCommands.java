package com.newhaven.gooddog;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Op-only admin/debug commands that drive the same {@link PackRoster}/{@link
 * Homecoming} paths players hit through taming and interaction — for admins and
 * headless/RCON testing. {@code list} reads the roster directly (no entity
 * scan), which is the correctness proof for the cap. The one exception is
 * {@code /gooddog dismiss confirm|keep}: unrestricted, because the shear-dismiss
 * confirm buttons run them as the clicking player (each resolves only that
 * player's own armed prompt).
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class GoodDogCommands {

    private static final SimpleCommandExceptionType NOT_A_DOG =
            new SimpleCommandExceptionType(Component.literal("Target is not a tamed wolf"));
    private static final SimpleCommandExceptionType NO_OWNER =
            new SimpleCommandExceptionType(Component.literal("That dog has no online owner"));

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("gooddog")
                .then(Commands.literal("register").requires(source -> source.hasPermission(2))
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::register)))
                .then(Commands.literal("release").requires(source -> source.hasPermission(2))
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::release)))
                .then(Commands.literal("info").requires(source -> source.hasPermission(2))
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::info)))
                .then(Commands.literal("list").requires(source -> source.hasPermission(2))
                        .executes(ctx -> list(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> list(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("bringhome").requires(source -> source.hasPermission(2))
                        .executes(ctx -> bringHome(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> bringHome(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("reconcile").requires(source -> source.hasPermission(2))
                        .executes(ctx -> reconcile(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> reconcile(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("recover").requires(source -> source.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(GoodDogCommands::recover))))
                // Player-facing: the shear-dismiss [Release]/[Keep] buttons run these (no op needed).
                .then(Commands.literal("dismiss")
                        .then(Commands.literal("confirm").executes(GoodDogCommands::dismissConfirm))
                        .then(Commands.literal("keep").executes(GoodDogCommands::dismissKeep))));
    }

    private static int dismissConfirm(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return GoodDogInteractions.confirmDismiss(ctx.getSource().getPlayerOrException()) ? 1 : 0;
    }

    private static int dismissKeep(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        GoodDogInteractions.keepDog(ctx.getSource().getPlayerOrException());
        return 1;
    }

    private static Wolf getDog(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (EntityArgument.getEntity(ctx, "dog") instanceof Wolf wolf && wolf.isTame()) {
            return wolf;
        }
        throw NOT_A_DOG.create();
    }

    private static ServerPlayer ownerOf(Wolf dog) throws CommandSyntaxException {
        if (dog.getOwner() instanceof ServerPlayer owner) {
            return owner;
        }
        throw NO_OWNER.create();
    }

    static String slotLine(DogSlot s) {
        String home = s.home()
                .map(g -> g.pos().getX() + "," + g.pos().getY() + "," + g.pos().getZ())
                .orElse("none");
        return String.format("%s [%s] %s home=%s%s",
                s.name().isEmpty() ? "(unnamed)" : s.name(),
                s.status().getSerializedName(),
                s.dogId().toString().substring(0, 8), home,
                s.isAway() ? " returnDay=" + s.returnDay() : "");
    }

    private static int register(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        ServerPlayer owner = ownerOf(dog);
        PackRoster.Register r = PackRoster.registerOnTame(owner, dog);
        ctx.getSource().sendSuccess(() -> Component.literal(switch (r) {
            case REGISTERED -> "Registered " + dog.getName().getString();
            case PACK_FULL -> owner.getName().getString() + "'s pack is full ("
                    + GoodDogConfig.MAX_DOGS.get() + ")";
            case ALREADY -> dog.getName().getString() + " is already a Good Dog";
        }), true);
        return r == PackRoster.Register.REGISTERED ? 1 : 0;
    }

    private static int release(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        ServerPlayer owner = ownerOf(dog);
        PackRoster.dismissToWild(owner, dog);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Released " + dog.getName().getString() + " to the wild"), true);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Optional<UUID> dogId = dog.getData(ModAttachments.DOG_ID);
        if (dogId.isEmpty() || !(dog.getOwner() instanceof ServerPlayer owner)) {
            ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " — plain wolf (not a Good Dog)"), false);
            return 0;
        }
        DogSlot slot = owner.getData(ModAttachments.DOG_ROSTER).byId(dogId.get()).orElse(null);
        ctx.getSource().sendSuccess(() -> Component.literal(
                slot == null ? "roster desync (no slot)" : slotLine(slot)), false);
        return slot == null ? 0 : 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        DogRoster roster = player.getData(ModAttachments.DOG_ROSTER);
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s: %d/%d dog(s) — %d home, %d away", player.getName().getString(),
                roster.count(), GoodDogConfig.MAX_DOGS.get(),
                roster.homeCount(), roster.awayCount())), false);
        for (DogSlot s : roster.slots()) {
            ctx.getSource().sendSuccess(() -> Component.literal("  " + slotLine(s)), false);
        }
        return roster.count();
    }

    private static int bringHome(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        int n = Homecoming.forceHome(player);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Brought " + n + " dog(s) home for " + player.getName().getString()), true);
        return n;
    }

    private static int reconcile(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        Homecoming.reconcile(player);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Reconciled " + player.getName().getString() + "'s pack"), true);
        return 1;
    }

    private static int recover(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        String name = StringArgumentType.getString(ctx, "name");
        PackRoster.Recover r = PackRoster.recover(player, name);
        ctx.getSource().sendSuccess(() -> Component.literal(switch (r) {
            case STARTED -> name + " is on the way home to " + player.getName().getString()
                    + "'s bed (waits there if they have no bed)";
            case NO_SUCH_DOG -> player.getName().getString() + " has no dog named " + name;
            case IS_AWAY -> name + " is already away and will come home on its own";
            case STILL_LOADED -> name + " is loaded in the world right now; not lost";
        }), true);
        return r == PackRoster.Recover.STARTED ? 1 : 0;
    }

    private GoodDogCommands() {}
}
