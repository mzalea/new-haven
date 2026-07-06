package com.newhaven.gooddog;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.newhaven.gooddog.skills.Skill;
import com.newhaven.gooddog.skills.SkillGoalManager;
import com.newhaven.gooddog.skills.Skills;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Debug/admin commands: /gooddog info|addxp|give-point|unlock. Op-only. */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class GoodDogCommands {

    private static final SimpleCommandExceptionType NOT_A_DOG =
            new SimpleCommandExceptionType(Component.literal("Target is not a tamed wolf"));
    private static final SimpleCommandExceptionType UNKNOWN_SKILL =
            new SimpleCommandExceptionType(Component.literal("Unknown skill"));

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("gooddog")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("info")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::info)))
                .then(Commands.literal("addxp")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(GoodDogCommands::addXp))))
                .then(Commands.literal("give-point")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(ctx -> givePoints(ctx, 1))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                        .executes(ctx -> givePoints(ctx,
                                                IntegerArgumentType.getInteger(ctx, "count"))))))
                .then(Commands.literal("unlock")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .then(Commands.argument("skill", ResourceLocationArgument.id())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                                                Skills.all().stream().map(Skill::id), builder))
                                        .executes(GoodDogCommands::unlock)))));
    }

    private static Wolf getDog(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (EntityArgument.getEntity(ctx, "dog") instanceof Wolf wolf && wolf.isTame()) {
            return wolf;
        }
        throw NOT_A_DOG.create();
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        int nextCost = t.level() < GoodDogConfig.MAX_LEVEL.get()
                ? GoodDogConfig.xpForLevel(t.level() + 1) : 0;
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s — level %d (%d/%d XP), %d point(s), skills: %s",
                dog.getName().getString(), t.level(), t.xp(), nextCost,
                t.unspentPoints(),
                t.unlockedSkills().isEmpty() ? "none" : t.unlockedSkills().toString())), false);
        return 1;
    }

    private static int addXp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        DogXp.addXp(dog, amount);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Gave " + amount + " XP to " + dog.getName().getString()), true);
        return 1;
    }

    private static int givePoints(CommandContext<CommandSourceStack> ctx, int count)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        dog.setData(ModAttachments.DOG_TRAINING,
                t.withProgress(t.xp(), t.level(), t.unspentPoints() + count));
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Gave " + count + " skill point(s) to " + dog.getName().getString()), true);
        return 1;
    }

    private static int unlock(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "skill");
        Skill skill = Skills.get(id);
        if (skill == null) {
            throw UNKNOWN_SKILL.create();
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (t.hasSkill(id)) {
            ctx.getSource().sendFailure(Component.literal("Skill already unlocked"));
            return 0;
        }
        // Debug command enforces the same rules the Phase 2 GUI will.
        if (skill.prereq() != null && !t.hasSkill(skill.prereq())) {
            ctx.getSource().sendFailure(Component.literal("Missing prerequisite: " + skill.prereq()));
            return 0;
        }
        if (t.unspentPoints() < skill.cost()) {
            ctx.getSource().sendFailure(Component.literal(
                    "Needs " + skill.cost() + " point(s), has " + t.unspentPoints()));
            return 0;
        }
        dog.setData(ModAttachments.DOG_TRAINING, t.withSkill(id, skill.cost()));
        SkillGoalManager.sync(dog);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Unlocked " + id + " on " + dog.getName().getString()), true);
        return 1;
    }

    private GoodDogCommands() {}
}
