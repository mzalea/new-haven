package com.newhaven.followers;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Op-only admin commands that drive the same {@link Roster}/{@link Homecoming}
 * paths players hit through taming and interaction, for admins and headless/RCON
 * testing. {@code list} reads the roster directly (no entity scan). The one
 * exception is {@code /followers dismiss confirm|keep}: unrestricted, because the
 * shear-dismiss buttons run them as the clicking player.
 */
@EventBusSubscriber(modid = NewHavenFollowersMod.MOD_ID)
public final class FollowersCommands {

    private static final SimpleCommandExceptionType NOT_A_FOLLOWER =
            new SimpleCommandExceptionType(Component.literal("Target is not a tamed animal that can be a follower"));
    private static final SimpleCommandExceptionType NO_OWNER =
            new SimpleCommandExceptionType(Component.literal("That animal has no online owner"));

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("followers")
                .then(Commands.literal("register").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("animal", EntityArgument.entity())
                                .executes(FollowersCommands::register)))
                .then(Commands.literal("release").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("animal", EntityArgument.entity())
                                .executes(FollowersCommands::release)))
                .then(Commands.literal("info").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("animal", EntityArgument.entity())
                                .executes(FollowersCommands::info)))
                .then(Commands.literal("mode").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("animal", EntityArgument.entity())
                                .then(Commands.literal("party").executes(ctx -> mode(ctx, FollowerMode.PARTY)))
                                .then(Commands.literal("stay").executes(ctx -> mode(ctx, FollowerMode.STAY)))))
                .then(Commands.literal("list").requires(s -> s.hasPermission(2))
                        .executes(ctx -> list(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> list(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("bringhome").requires(s -> s.hasPermission(2))
                        .executes(ctx -> bringHome(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> bringHome(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("reconcile").requires(s -> s.hasPermission(2))
                        .executes(ctx -> reconcile(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> reconcile(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("recover").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(FollowersCommands::recover))))
                .then(Commands.literal("migrate").requires(s -> s.hasPermission(2))
                        .executes(ctx -> migrate(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> migrate(ctx, EntityArgument.getPlayer(ctx, "player")))))
                // Player-facing: the shear-dismiss [Set free]/[Keep] buttons run these (no op needed).
                .then(Commands.literal("dismiss")
                        .then(Commands.literal("confirm").executes(FollowersCommands::dismissConfirm))
                        .then(Commands.literal("keep").executes(FollowersCommands::dismissKeep))));
    }

    private static int dismissConfirm(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return DismissInteractions.confirmDismiss(ctx.getSource().getPlayerOrException()) ? 1 : 0;
    }

    private static int dismissKeep(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DismissInteractions.keepFollower(ctx.getSource().getPlayerOrException());
        return 1;
    }

    private static Follower getFollower(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Follower f = Followers.of(EntityArgument.getEntity(ctx, "animal")).orElse(null);
        if (f == null || !f.isTamed()) {
            throw NOT_A_FOLLOWER.create();
        }
        return f;
    }

    private static ServerPlayer ownerOf(CommandContext<CommandSourceStack> ctx, Follower f) throws CommandSyntaxException {
        ServerPlayer owner = f.ownerUuid()
                .map(id -> ctx.getSource().getServer().getPlayerList().getPlayer(id)).orElse(null);
        if (owner == null) {
            throw NO_OWNER.create();
        }
        return owner;
    }

    static String slotLine(FollowerSlot s) {
        String anchor = s.anchor()
                .map(g -> g.pos().getX() + "," + g.pos().getY() + "," + g.pos().getZ())
                .orElse("none");
        return String.format("%s [%s] %s mode=%s %s anchor=%s%s",
                s.name().isEmpty() ? "(unnamed)" : s.name(),
                s.status().getSerializedName(), s.entityType(),
                s.mode().getSerializedName(),
                s.id().toString().substring(0, 8), anchor,
                s.isAway() ? " returnDay=" + s.returnDay() : "");
    }

    private static int register(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Follower f = getFollower(ctx);
        ServerPlayer owner = ownerOf(ctx, f);
        Roster.Register r = Roster.register(owner, f);
        String name = f.mob().getName().getString();
        ctx.getSource().sendSuccess(() -> Component.literal(switch (r) {
            case JOINED_PARTY -> "Registered " + name + ": in the party";
            case STAYING -> "Registered " + name + ": staying (party full)";
            case ALREADY -> name + " is already a follower";
        }), true);
        return r == Roster.Register.ALREADY ? 0 : 1;
    }

    private static int release(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Follower f = getFollower(ctx);
        ServerPlayer owner = ownerOf(ctx, f);
        String name = f.mob().getName().getString();
        Roster.dismissToWild(owner, f);
        ctx.getSource().sendSuccess(() -> Component.literal("Released " + name + " to the wild"), true);
        return 1;
    }

    private static int mode(CommandContext<CommandSourceStack> ctx, FollowerMode mode) throws CommandSyntaxException {
        Follower f = getFollower(ctx);
        ServerPlayer owner = ownerOf(ctx, f);
        Roster.Mode r = Roster.setMode(owner, f, mode);
        String name = f.mob().getName().getString();
        ctx.getSource().sendSuccess(() -> Component.literal(switch (r) {
            case PARTY -> name + " is in the party";
            case STAY -> name + " is staying";
            case PARTY_FULL -> owner.getName().getString() + "'s party is full";
            case NOT_YOURS -> name + " is not a registered follower of " + owner.getName().getString();
        }), true);
        return r == Roster.Mode.PARTY || r == Roster.Mode.STAY ? 1 : 0;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Follower f = getFollower(ctx);
        Optional<FollowerLink> link = f.link();
        ServerPlayer owner = f.ownerUuid()
                .map(id -> ctx.getSource().getServer().getPlayerList().getPlayer(id)).orElse(null);
        if (link.isEmpty() || owner == null) {
            ctx.getSource().sendSuccess(() -> Component.literal(
                    f.mob().getName().getString() + ": tamed, not a follower (or owner offline)"), false);
            return 0;
        }
        FollowerSlot slot = owner.getData(FollowerAttachments.ROSTER).byId(link.get().followerId()).orElse(null);
        ctx.getSource().sendSuccess(() -> Component.literal(
                slot == null ? "roster desync (linked, no slot)" : slotLine(slot)), false);
        return slot == null ? 0 : 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        FollowerRoster roster = player.getData(FollowerAttachments.ROSTER);
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s: %d follower(s), party %d/%d, %d away", player.getName().getString(),
                roster.count(), roster.partyCount(), FollowersConfig.MAX_PARTY.get(), roster.awayCount())), false);
        for (FollowerSlot s : roster.slots()) {
            ctx.getSource().sendSuccess(() -> Component.literal("  " + slotLine(s)), false);
        }
        return roster.count();
    }

    private static int bringHome(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        int n = Homecoming.forceHome(player);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Brought " + n + " follower(s) home for " + player.getName().getString()), true);
        return n;
    }

    private static int reconcile(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        Homecoming.reconcile(player);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Reconciled " + player.getName().getString() + "'s followers"), true);
        return 1;
    }

    private static int recover(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        String name = StringArgumentType.getString(ctx, "name");
        Roster.Recover r = Roster.recover(player, name);
        ctx.getSource().sendSuccess(() -> Component.literal(switch (r) {
            case STARTED -> name + " is on the way home to " + player.getName().getString()
                    + "'s bed (waits there if they have no bed)";
            case NO_SUCH_FOLLOWER -> player.getName().getString() + " has no follower named " + name;
            case IS_AWAY -> name + " is already away and will come home on its own";
            case STILL_LOADED -> name + " is loaded in the world right now; not lost";
        }), true);
        return r == Roster.Recover.STARTED ? 1 : 0;
    }

    private static int migrate(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        int n = LegacyGoodDog.migrate(player);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Migrated " + n + " gooddog slot(s) for " + player.getName().getString()), true);
        return n;
    }

    private FollowersCommands() {}
}
