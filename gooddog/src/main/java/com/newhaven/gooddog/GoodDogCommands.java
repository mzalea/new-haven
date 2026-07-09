package com.newhaven.gooddog;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.newhaven.gooddog.patrol.HoldManager;
import com.newhaven.gooddog.patrol.InterceptSystem;
import com.newhaven.gooddog.trail.Courier;
import com.newhaven.gooddog.working.Fetch;
import com.newhaven.gooddog.working.Herd;
import com.newhaven.gooddog.working.Muster;
import com.newhaven.gooddog.trail.CourierState;
import com.newhaven.gooddog.trail.Lead;
import com.newhaven.gooddog.trail.LeadHome;
import com.newhaven.gooddog.trail.Saddlebag;
import com.newhaven.gooddog.trail.Scout;
import com.newhaven.gooddog.signals.DogSignal;
import com.newhaven.gooddog.signals.DogSignals;
import com.newhaven.gooddog.skills.ComposureBand;
import com.newhaven.gooddog.skills.Skill;
import com.newhaven.gooddog.skills.SkillGoalManager;
import com.newhaven.gooddog.skills.SkillTree;
import com.newhaven.gooddog.skills.Skills;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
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
    private static final SimpleCommandExceptionType NOT_A_COLLAR =
            new SimpleCommandExceptionType(Component.literal("Target is not a keepsake collar item"));
    private static final SimpleCommandExceptionType UNKNOWN_SOURCE =
            new SimpleCommandExceptionType(Component.literal("Source must be meal, activity, or time"));
    private static final SimpleCommandExceptionType NOT_A_MOB =
            new SimpleCommandExceptionType(Component.literal("Target is not a mob"));

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        var items = ItemArgument.item(event.getBuildContext());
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
                                        .executes(GoodDogCommands::unlock))))
                .then(Commands.literal("reset")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::reset)))
                .then(Commands.literal("earn")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(GoodDogCommands::earn))))
                .then(Commands.literal("bond")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::bond)))
                .then(Commands.literal("unbond")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::unbond)))
                .then(Commands.literal("call")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(ctx -> call(ctx, null))
                                .then(Commands.literal("swap")
                                        .then(Commands.argument("out", EntityArgument.entity())
                                                .executes(ctx -> call(ctx,
                                                        getWolf(ctx, "out")))))))
                .then(Commands.literal("home")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::home)))
                .then(Commands.literal("revive")
                        .then(Commands.argument("collar", EntityArgument.entity())
                                .executes(GoodDogCommands::revive)))
                .then(Commands.literal("setcare")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .then(Commands.argument("bond", IntegerArgumentType.integer(0))
                                        .then(Commands.argument("streak", IntegerArgumentType.integer(0))
                                                .executes(GoodDogCommands::setCare)))))
                .then(Commands.literal("bucket")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .then(Commands.argument("source", StringArgumentType.word())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                                new String[]{"meal", "activity", "time"}, b))
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                                .executes(GoodDogCommands::bucket)))))
                .then(Commands.literal("setlevel")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .then(Commands.argument("level", IntegerArgumentType.integer(0))
                                        .executes(GoodDogCommands::setLevel))))
                .then(Commands.literal("composure")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::composure)))
                .then(Commands.literal("retrain")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::retrainRequest)
                                .then(Commands.literal("now")
                                        .executes(GoodDogCommands::retrainNow))))
                .then(Commands.literal("signal")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::signalQuery)
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                                java.util.Arrays.stream(DogSignal.values())
                                                        .map(s -> s.name().toLowerCase(
                                                                java.util.Locale.ROOT)), b))
                                        .executes(GoodDogCommands::signalEmit))))
                .then(Commands.literal("hold")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::holdStatus)
                                .then(Commands.argument("target", EntityArgument.entity())
                                        .executes(GoodDogCommands::holdStart))))
                .then(Commands.literal("release")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::holdRelease)))
                .then(Commands.literal("intercept")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .then(Commands.argument("target", EntityArgument.entity())
                                        .executes(GoodDogCommands::intercept))))
                .then(Commands.literal("lead")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::leadStatus)
                                .then(Commands.literal("stop")
                                        .executes(GoodDogCommands::leadStop))
                                .then(Commands.argument("follower", EntityArgument.entity())
                                        .then(Commands.argument("to", Vec3Argument.vec3())
                                                .executes(GoodDogCommands::leadStart)))))
                .then(Commands.literal("saddlebag")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::saddlebagList)
                                .then(Commands.literal("open")
                                        .executes(GoodDogCommands::saddlebagOpen))
                                .then(Commands.literal("add")
                                        .then(Commands.argument("item", items)
                                                .then(Commands.argument("count",
                                                                IntegerArgumentType.integer(1, 64))
                                                        .executes(GoodDogCommands::saddlebagAdd))))))
                .then(Commands.literal("courier")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::courierStatus)
                                .then(Commands.literal("bind")
                                        .then(Commands.argument("to", Vec3Argument.vec3())
                                                .executes(GoodDogCommands::courierBind)))
                                .then(Commands.literal("bindplayer")
                                        .then(Commands.argument("uuid", UuidArgument.uuid())
                                                .executes(GoodDogCommands::courierBindPlayer)))
                                .then(Commands.literal("send")
                                        .executes(GoodDogCommands::courierSend))))
                .then(Commands.literal("scout")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::scoutStatus)
                                .then(Commands.literal("on").executes(GoodDogCommands::scoutOn))
                                .then(Commands.literal("off").executes(GoodDogCommands::scoutOff))
                                .then(Commands.literal("heading")
                                        .then(Commands.argument("dx", DoubleArgumentType.doubleArg())
                                                .then(Commands.argument("dz", DoubleArgumentType.doubleArg())
                                                        .executes(GoodDogCommands::scoutHeading))))))
                .then(Commands.literal("leadhome")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .then(Commands.literal("death")
                                        .executes(GoodDogCommands::leadHomeDeath))
                                .then(Commands.literal("dog")
                                        .then(Commands.argument("lost", EntityArgument.entity())
                                                .executes(GoodDogCommands::leadHomeLostDog)))
                                .then(Commands.literal("rescue")
                                        .then(Commands.argument("uuid", UuidArgument.uuid())
                                                .executes(GoodDogCommands::leadHomeRescue)))
                                .then(Commands.literal("cancel")
                                        .executes(GoodDogCommands::leadHomeCancel))))
                .then(Commands.literal("whistle")
                        .then(Commands.argument("uuid", UuidArgument.uuid())
                                .then(Commands.argument("at", Vec3Argument.vec3())
                                        .executes(GoodDogCommands::whistle))))
                .then(Commands.literal("fetch")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::fetchNearest)
                                .then(Commands.argument("item", EntityArgument.entity())
                                        .executes(GoodDogCommands::fetchItem))
                                .then(Commands.literal("cancel")
                                        .executes(GoodDogCommands::fetchCancel))))
                .then(Commands.literal("herd")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::herdStatus)
                                .then(Commands.literal("stop")
                                        .executes(GoodDogCommands::herdStop))
                                .then(Commands.argument("to", Vec3Argument.vec3())
                                        .executes(GoodDogCommands::herdStart))))
                .then(Commands.literal("muster")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::musterStart)
                                .then(Commands.literal("stop")
                                        .executes(GoodDogCommands::musterStop))))
                .then(Commands.literal("howl")
                        .then(Commands.argument("dog", EntityArgument.entity())
                                .executes(GoodDogCommands::packHowl))));
    }

    private static Wolf getDog(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return getWolf(ctx, "dog");
    }

    private static Wolf getWolf(CommandContext<CommandSourceStack> ctx, String arg)
            throws CommandSyntaxException {
        if (EntityArgument.getEntity(ctx, arg) instanceof Wolf wolf && wolf.isTame()) {
            return wolf;
        }
        throw NOT_A_DOG.create();
    }

    /** The shared human-readable dog summary, used by {@code info} and {@code revive}. */
    static String infoLine(Wolf dog) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        int nextCost = t.level() < GoodDogConfig.MAX_LEVEL.get()
                ? GoodDogConfig.xpForLevel(t.level() + 1) : 0;
        String roster = String.format("bonded=%b party=%b home=%s",
                t.bonded(), t.inParty(),
                t.home().map(p -> p.getX() + "," + p.getY() + "," + p.getZ()).orElse("none"));
        String care = String.format("bond=%d streak=%d craving=%s buckets=%d/%d/%d",
                t.bond(), t.careStreak(), t.craving(), t.mealXp(), t.activityXp(), t.timeXp());
        String career = String.format("career=%s%s",
                t.career().map(Skill.Line::key).orElse("none"),
                t.retrainPending() ? " (retraining)" : "");
        return String.format("%s — level %d (%d/%d XP), %d point(s), skills: %s | %s | %s | %s",
                dog.getName().getString(), t.level(), t.xp(), nextCost, t.unspentPoints(),
                t.unlockedSkills().isEmpty() ? "none" : t.unlockedSkills().toString(),
                career, roster, care);
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        ctx.getSource().sendSuccess(() -> Component.literal(infoLine(dog)), false);
        return 1;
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

    private static int earn(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        boolean earned = DogXp.earn(dog, amount);
        ctx.getSource().sendSuccess(() -> Component.literal(earned
                ? "Dog earned " + amount + " XP from activity"
                : "Dog earned nothing (not a party dog)"), true);
        return earned ? 1 : 0;
    }

    private static int bond(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        PackRoster.Result r = PackRoster.bond(dog);
        boolean party = dog.getData(ModAttachments.DOG_TRAINING).inParty();
        switch (r) {
            case BONDED_OK -> ctx.getSource().sendSuccess(() -> Component.literal(
                    "Bonded " + dog.getName().getString()
                            + (party ? " and added to the party" : " (party full — staying home)")), true);
            case ALREADY_BONDED -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already bonded"));
            default -> { }
        }
        return r == PackRoster.Result.BONDED_OK ? 1 : 0;
    }

    private static int unbond(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        PackRoster.Result r = PackRoster.unbond(dog);
        switch (r) {
            case UNBONDED_OK -> ctx.getSource().sendSuccess(() -> Component.literal(
                    "Unbonded " + dog.getName().getString() + " (training kept)"), true);
            case NOT_BONDED -> ctx.getSource().sendFailure(
                    Component.literal("Dog is not bonded"));
            default -> { }
        }
        return r == PackRoster.Result.UNBONDED_OK ? 1 : 0;
    }

    private static int call(CommandContext<CommandSourceStack> ctx, Wolf swapOut)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        PackRoster.Result r = PackRoster.callToParty(dog, swapOut);
        switch (r) {
            case JOINED_PARTY -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " joined the party"), true);
            case SWAPPED_IN -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " swapped into the party"), true);
            case ALREADY_IN_PARTY -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already in the party"));
            case PARTY_FULL -> ctx.getSource().sendFailure(Component.literal(
                    "Party is full (" + PackRoster.partyCount(dog) + "/"
                            + GoodDogConfig.PARTY_CAP.get() + ") — send one home first"));
            case NOT_BONDED -> ctx.getSource().sendFailure(
                    Component.literal("Dog is not bonded — bond it first"));
            default -> { }
        }
        return r == PackRoster.Result.JOINED_PARTY || r == PackRoster.Result.SWAPPED_IN ? 1 : 0;
    }

    private static int home(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        PackRoster.Result r = PackRoster.sendHome(dog);
        switch (r) {
            case SENT_HOME -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " went home"), true);
            case ALREADY_HOME -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already home"));
            case NOT_BONDED -> ctx.getSource().sendFailure(
                    Component.literal("Dog is not bonded"));
            default -> { }
        }
        return r == PackRoster.Result.SENT_HOME ? 1 : 0;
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

    private static int bucket(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        String sourceName = StringArgumentType.getString(ctx, "source");
        CareMath.Source source;
        try {
            source = CareMath.Source.valueOf(sourceName.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw UNKNOWN_SOURCE.create();
        }
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        DogCare.EarnResult r = DogCare.earn(dog, source, amount);
        if (!r.eligible()) {
            ctx.getSource().sendFailure(Component.literal(
                    "Dog earned nothing (not a party dog)"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s earned %d %s XP%s%s%s — bond=%d craving=%s",
                dog.getName().getString(), r.applied(), sourceName,
                r.capped() ? " (capped at daily limit)" : "",
                r.leveled() ? " [LEVEL UP]" : "",
                r.cravingSatisfied() ? " [craving satisfied!]" : "",
                r.bond(), r.craving())), true);
        return 1;
    }

    private static int setLevel(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        int level = Math.min(IntegerArgumentType.getInteger(ctx, "level"),
                GoodDogConfig.MAX_LEVEL.get());
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        // Set the level directly (fresh XP bar, the points curve's grant for this
        // level) and re-sync so the level-gated composure band-set attaches
        // immediately.
        dog.setData(ModAttachments.DOG_TRAINING,
                t.withProgress(0, level, GoodDogConfig.pointsForLevel(level)));
        SkillGoalManager.sync(dog);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Set " + dog.getName().getString() + " to level " + level), true);
        return 1;
    }

    private static int composure(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        int level = dog.getData(ModAttachments.DOG_TRAINING).level();
        ComposureBand band = ComposureBand.forLevel(level);
        List<ComposureBand> attached = SkillGoalManager.attachedBands(dog);
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s — composure band %s (level %d), goals attached: %s",
                dog.getName().getString(), band, level, attached)), false);
        return 1;
    }

    private static int setCare(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        int bond = IntegerArgumentType.getInteger(ctx, "bond");
        int streak = IntegerArgumentType.getInteger(ctx, "streak");
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        dog.setData(ModAttachments.DOG_TRAINING, t.withBond(bond).withCareStreak(streak));
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Set care on " + dog.getName().getString() + ": bond=" + bond + " streak=" + streak), true);
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        SkillTree.reset(dog);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Reset training on " + dog.getName().getString()), true);
        return 1;
    }

    private static int unlock(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "skill");
        Skill skill = Skills.get(id);
        if (skill == null) {
            throw UNKNOWN_SKILL.create();
        }
        // Shared with the Phase 2 training-screen payload, so both enforce the
        // same rules; the command just phrases the result for chat.
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        SkillTree.UnlockResult result = SkillTree.tryUnlock(dog, id);
        switch (result) {
            case OK -> {
                ctx.getSource().sendSuccess(() -> Component.literal(
                        "Unlocked " + id + " on " + dog.getName().getString()), true);
                return 1;
            }
            case ALREADY_OWNED ->
                    ctx.getSource().sendFailure(Component.literal("Skill already unlocked"));
            case MISSING_PREREQ ->
                    ctx.getSource().sendFailure(Component.literal("Missing prerequisite: " + skill.prereq()));
            case CAREER_LOCKED ->
                    ctx.getSource().sendFailure(Component.literal(
                            "Career locked: this dog's career is "
                                    + t.career().map(Skill.Line::key).orElse("none")
                                    + " — one career per dog (retrain to change)"));
            case NOT_ENOUGH_POINTS ->
                    ctx.getSource().sendFailure(Component.literal(
                            "Needs " + skill.cost() + " point(s), has " + t.unspentPoints()));
            case UNKNOWN_SKILL -> throw UNKNOWN_SKILL.create();
        }
        return 0;
    }

    /** Same validated path as feeding the Retraining Biscuit (§5 ceremony). */
    private static int retrainRequest(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Retraining.RequestResult r = Retraining.request(dog);
        switch (r) {
            case REQUESTED -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString()
                            + " will retrain after a night at home"), true);
            case NO_CAREER -> ctx.getSource().sendFailure(
                    Component.literal("Dog has no career to retrain"));
            case ALREADY_PENDING -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already retraining"));
        }
        return r == Retraining.RequestResult.REQUESTED ? 1 : 0;
    }

    /** Debug: complete a career retrain immediately, skipping the night at home. */
    private static int retrainNow(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        var old = Retraining.retireNow(dog);
        if (old.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("Dog has no career to retrain"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(
                dog.getName().getString() + " retired its " + old.get().key()
                        + " career — " + infoLine(dog)), true);
        return 1;
    }

    /** Fire a bark/posture signal on demand — the framework's RCON stimulus. */
    private static int signalEmit(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        String name = StringArgumentType.getString(ctx, "name");
        DogSignal signal = DogSignal.byName(name);
        if (signal == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown signal: " + name
                    + " (postures = threats, barks = status)"));
            return 0;
        }
        DogSignals.emit(dog, signal, "debug");
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s signals %s (%s%s)", dog.getName().getString(), signal,
                signal.channel(),
                signal.poseKey() != null ? ", pose " + signal.poseKey() : "")), true);
        return 1;
    }

    private static int signalQuery(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        DogSignals.Emitted last = DogSignals.last(dog);
        if (last == null) {
            ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " — last signal: none"), false);
            return 0;
        }
        long age = dog.level().getGameTime() - last.gameTime();
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s — last signal: %s (%s) %d tick(s) ago",
                dog.getName().getString(), last.signal(), last.signal().channel(), age)), false);
        return 1;
    }

    private static Mob getHostile(CommandContext<CommandSourceStack> ctx, String arg)
            throws CommandSyntaxException {
        if (EntityArgument.getEntity(ctx, arg) instanceof Mob mob) {
            return mob;
        }
        throw NOT_A_MOB.create();
    }

    /** ★Take Hold (§5 G3): the commanded pin — same path the whistle/GUI use. */
    private static int holdStart(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Mob target = getHostile(ctx, "target");
        HoldManager.StartResult r = HoldManager.start(dog, target);
        switch (r) {
            case HELD -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " takes hold of "
                            + target.getType().toShortString() + " (pinned, zero damage)"), true);
            case NOT_TRAINED -> ctx.getSource().sendFailure(
                    Component.literal("Dog has not learned Take Hold"));
            case ALREADY_HOLDING -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already holding — one hold at a time"));
            case NO_BOSSES -> ctx.getSource().sendFailure(
                    Component.literal("Take Hold works on no bosses, ever"));
            case NOT_HOSTILE -> ctx.getSource().sendFailure(
                    Component.literal("Take Hold pins hostile mobs only"));
            case DEAD -> ctx.getSource().sendFailure(
                    Component.literal("Target is already down"));
        }
        return r == HoldManager.StartResult.HELD ? 1 : 0;
    }

    private static int holdStatus(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        HoldManager.Hold hold = HoldManager.holding(dog);
        ctx.getSource().sendSuccess(() -> Component.literal(hold == null
                ? dog.getName().getString() + " — holding nothing"
                : String.format("%s — holding %s, hits taken %d",
                        dog.getName().getString(),
                        hold.target().getType().toShortString(), hold.hitsTaken())), false);
        return hold != null ? 1 : 0;
    }

    private static int holdRelease(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        if (HoldManager.release(dog, "released by command")) {
            ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " released its hold"), true);
            return 1;
        }
        ctx.getSource().sendFailure(Component.literal("Dog is not holding anything"));
        return 0;
    }

    /** Debug stimulus for G2 Intercept — same validated path the scan uses. */
    private static int intercept(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Mob target = getHostile(ctx, "target");
        InterceptSystem.Result r = InterceptSystem.interceptNow(dog, target);
        switch (r) {
            case INTERCEPTED -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " intercepted "
                            + target.getType().toShortString() + " (bodyblock, zero damage)"), true);
            case ON_COOLDOWN -> ctx.getSource().sendFailure(
                    Component.literal("Intercept is on cooldown"));
            case NOT_TRAINED -> ctx.getSource().sendFailure(
                    Component.literal("Dog has not learned Intercept"));
            case PASSIVE_SIT -> ctx.getSource().sendFailure(
                    Component.literal("Dog is sitting (passive) — it won't engage"));
        }
        return r == InterceptSystem.Result.INTERCEPTED ? 1 : 0;
    }

    /** Shared Lead behavior (§5): debug start on the same path Courier/Lead Home use. */
    private static int leadStart(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        if (!(EntityArgument.getEntity(ctx, "follower") instanceof LivingEntity follower)) {
            throw NOT_A_MOB.create();
        }
        Vec3 to = Vec3Argument.getVec3(ctx, "to");
        Lead.start(dog, follower, to, "debug");
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s leads %s to (%d, %d, %d)", dog.getName().getString(),
                follower.getName().getString(), (int) to.x, (int) to.y, (int) to.z)), true);
        return 1;
    }

    private static int leadStatus(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Lead.Guide guide = Lead.guiding(dog);
        ctx.getSource().sendSuccess(() -> Component.literal(guide == null
                ? dog.getName().getString() + " — not leading"
                : String.format("%s — leading %s to (%d, %d, %d), %s",
                        dog.getName().getString(), guide.follower().getName().getString(),
                        (int) guide.destination().x, (int) guide.destination().y,
                        (int) guide.destination().z,
                        guide.waiting() ? "waiting for them" : "trotting ahead")), false);
        return guide != null ? 1 : 0;
    }

    private static int leadStop(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        if (Lead.stop(dog, "stopped by command")) {
            ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " stopped leading"), true);
            return 1;
        }
        ctx.getSource().sendFailure(Component.literal("Dog is not leading anyone"));
        return 0;
    }

    // --- C line (§5): saddlebag / courier / scout / lead home ----------------

    private static int saddlebagList(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        var items = Saddlebag.items(dog);
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s — saddlebag (%d/%d): %s", dog.getName().getString(),
                items.size(), Saddlebag.SIZE, items.isEmpty() ? "empty" : items.toString())), false);
        return items.size();
    }

    private static int saddlebagOpen(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        if (!(ctx.getSource().getEntity() instanceof net.minecraft.world.entity.player.Player player)) {
            ctx.getSource().sendFailure(Component.literal("Only a player can open the bag"));
            return 0;
        }
        Saddlebag.open(dog, player);
        return 1;
    }

    private static int saddlebagAdd(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        int count = IntegerArgumentType.getInteger(ctx, "count");
        ItemStack stack = ItemArgument.getItem(ctx, "item").createItemStack(count, false);
        if (!Saddlebag.add(dog, stack)) {
            ctx.getSource().sendFailure(Component.literal("The saddlebag is full (5 slots)"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Packed " + stack.getCount() + "x " + stack.getHoverName().getString()
                        + " into " + dog.getName().getString() + "'s saddlebag"), true);
        return 1;
    }

    private static int courierStatus(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        CourierState s = dog.getData(ModAttachments.COURIER);
        String phase = s.traveling() ? "traveling (ETA tick " + s.arriveAt() + ")"
                : s.waitingOffline() ? "waiting for the recipient" : "idle";
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s — courier: %s | bound point=%s player=%s | bag %d/%d",
                dog.getName().getString(), phase,
                s.boundPoint().map(p -> p.getX() + "," + p.getY() + "," + p.getZ()).orElse("none"),
                s.boundPlayer().map(Object::toString).orElse("none"),
                Saddlebag.items(dog).size(), Saddlebag.SIZE)), false);
        return 1;
    }

    private static int courierBind(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Vec3 to = Vec3Argument.getVec3(ctx, "to");
        var pos = net.minecraft.core.BlockPos.containing(to);
        dog.setData(ModAttachments.COURIER,
                dog.getData(ModAttachments.COURIER).withBoundPoint(java.util.Optional.of(pos)));
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s bound to point (%d, %d, %d)", dog.getName().getString(),
                pos.getX(), pos.getY(), pos.getZ())), true);
        return 1;
    }

    private static int courierBindPlayer(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        java.util.UUID uuid = UuidArgument.getUuid(ctx, "uuid");
        dog.setData(ModAttachments.COURIER,
                dog.getData(ModAttachments.COURIER).withBoundPlayer(java.util.Optional.of(uuid)));
        ctx.getSource().sendSuccess(() -> Component.literal(
                dog.getName().getString() + " bound to player " + uuid), true);
        return 1;
    }

    private static int courierSend(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Courier.SendResult r = Courier.send(dog);
        switch (r) {
            case SENT -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " departs on its courier run"), true);
            case WAITING_OFFLINE -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " waits — the recipient is offline"), true);
            case NOT_TRAINED -> ctx.getSource().sendFailure(
                    Component.literal("Dog has not learned Courier"));
            case NO_BINDING -> ctx.getSource().sendFailure(
                    Component.literal("Nothing bound — bind a point or player first"));
            case ALREADY_OUT -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already out on a run"));
        }
        return r == Courier.SendResult.SENT || r == Courier.SendResult.WAITING_OFFLINE ? 1 : 0;
    }

    private static int scoutOn(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Scout.Result r = Scout.start(dog);
        if (r == Scout.Result.NOT_TRAINED) {
            ctx.getSource().sendFailure(Component.literal("Dog has not learned Scout"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(
                dog.getName().getString() + " ranges ahead"), true);
        return 1;
    }

    private static int scoutOff(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        if (Scout.stop(dog) == Scout.Result.NOT_SCOUTING) {
            ctx.getSource().sendFailure(Component.literal("Dog is not scouting"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(
                dog.getName().getString() + " falls back in"), true);
        return 1;
    }

    private static int scoutHeading(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        double dx = DoubleArgumentType.getDouble(ctx, "dx");
        double dz = DoubleArgumentType.getDouble(ctx, "dz");
        if (Scout.setHeading(dog, dx, dz) == Scout.Result.NOT_SCOUTING) {
            ctx.getSource().sendFailure(Component.literal("Dog is not scouting"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "%s scouts along (%.1f, %.1f)", dog.getName().getString(), dx, dz)), true);
        return 1;
    }

    private static int scoutStatus(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Scout.State s = Scout.state(dog);
        ctx.getSource().sendSuccess(() -> Component.literal(s == null
                ? dog.getName().getString() + " — not scouting"
                : String.format("%s — scouting, %d point(s) visited",
                        dog.getName().getString(), s.pointsVisited)), false);
        return s != null ? 1 : 0;
    }

    private static int leadHomeDeath(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        return leadHomeResult(ctx, LeadHome.trailDeathPoint(getDog(ctx)));
    }

    private static int leadHomeLostDog(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        return leadHomeResult(ctx, LeadHome.trailLostDog(getDog(ctx), getWolf(ctx, "lost")));
    }

    private static int leadHomeRescue(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        return leadHomeResult(ctx,
                LeadHome.trailRescue(getDog(ctx), UuidArgument.getUuid(ctx, "uuid")));
    }

    private static int leadHomeCancel(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        if (LeadHome.cancel(dog)) {
            ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " leaves the trail"), true);
            return 1;
        }
        ctx.getSource().sendFailure(Component.literal("Dog is not on a trail"));
        return 0;
    }

    private static int leadHomeResult(CommandContext<CommandSourceStack> ctx, LeadHome.Result r) {
        switch (r) {
            case STARTED -> ctx.getSource().sendSuccess(() -> Component.literal(
                    "The dog runs the trail"), true);
            case GUIDING -> ctx.getSource().sendSuccess(() -> Component.literal(
                    "The dog leads the way"), true);
            case NOT_TRAINED -> ctx.getSource().sendFailure(
                    Component.literal("Dog has not learned Lead Home"));
            case NO_DEATH_POINT -> ctx.getSource().sendFailure(
                    Component.literal("No death point to trail to"));
            case OWNER_OFFLINE -> ctx.getSource().sendFailure(
                    Component.literal("The owner isn't here to trail for"));
            case NOT_YOUR_DOG -> ctx.getSource().sendFailure(
                    Component.literal("That is not one of the owner's dogs"));
            case NOT_LOST -> ctx.getSource().sendFailure(
                    Component.literal("That dog isn't lost — it's right here"));
            case NO_CONSENT -> ctx.getSource().sendFailure(Component.literal(
                    "No rescue whistle blown — tracking is consent-only, dogs never hunt players"));
            case ALREADY_ON_A_TRAIL -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already on a trail"));
        }
        return r == LeadHome.Result.STARTED || r == LeadHome.Result.GUIDING ? 1 : 0;
    }

    /** Debug flag-setter on the same path the rescue whistle item uses. */
    private static int whistle(CommandContext<CommandSourceStack> ctx) {
        java.util.UUID uuid = UuidArgument.getUuid(ctx, "uuid");
        Vec3 at = Vec3Argument.getVec3(ctx, "at");
        LeadHome.blowWhistle(uuid, net.minecraft.core.BlockPos.containing(at),
                ctx.getSource().getLevel().getGameTime());
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Rescue whistle blown for " + uuid), true);
        return 1;
    }

    // --- W line (§5): fetch / herd / muster ------------------------------------------

    private static int fetchNearest(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Fetch.Result r = Fetch.fetchNearest(dog);
        switch (r) {
            case STARTED -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " goes to fetch it"), true);
            case NOT_TRAINED -> ctx.getSource().sendFailure(
                    Component.literal("Dog has not learned Fetch"));
            case NO_ITEM -> ctx.getSource().sendFailure(
                    Component.literal("No item in range to fetch"));
            case ALREADY_FETCHING -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already fetching"));
        }
        return r == Fetch.Result.STARTED ? 1 : 0;
    }

    private static int fetchItem(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        if (!(EntityArgument.getEntity(ctx, "item") instanceof ItemEntity item)) {
            ctx.getSource().sendFailure(Component.literal("Target is not a dropped item"));
            return 0;
        }
        Fetch.Result r = Fetch.start(dog, item);
        switch (r) {
            case STARTED -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " fetches " + item.getItem().getHoverName().getString()),
                    true);
            case NOT_TRAINED -> ctx.getSource().sendFailure(
                    Component.literal("Dog has not learned Fetch"));
            case ALREADY_FETCHING -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already fetching"));
            default -> { }
        }
        return r == Fetch.Result.STARTED ? 1 : 0;
    }

    private static int fetchCancel(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        if (Fetch.cancel(dog)) {
            ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " drops the fetch"), true);
            return 1;
        }
        ctx.getSource().sendFailure(Component.literal("Dog is not fetching"));
        return 0;
    }

    private static int herdStart(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Vec3 to = Vec3Argument.getVec3(ctx, "to");
        Herd.Result r = Herd.start(dog, to);
        switch (r) {
            case HERDING -> ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                    "%s herds animals toward (%d, %d, %d)",
                    dog.getName().getString(), (int) to.x, (int) to.y, (int) to.z)), true);
            case NOT_TRAINED -> ctx.getSource().sendFailure(
                    Component.literal("Dog has not learned Herd"));
            case ALREADY_HERDING -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already herding"));
        }
        return r == Herd.Result.HERDING ? 1 : 0;
    }

    private static int herdStatus(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Herd.Session s = Herd.session(dog);
        ctx.getSource().sendSuccess(() -> Component.literal(s == null
                ? dog.getName().getString() + " — not herding"
                : String.format("%s — herding toward (%d, %d, %d)",
                        dog.getName().getString(), (int) s.target.x, (int) s.target.y,
                        (int) s.target.z)), false);
        return s != null ? 1 : 0;
    }

    private static int herdStop(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        if (Herd.stop(dog)) {
            ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " stops herding"), true);
            return 1;
        }
        ctx.getSource().sendFailure(Component.literal("Dog is not herding"));
        return 0;
    }

    private static int musterStart(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        Muster.Result r = Muster.start(dog);
        switch (r) {
            case STARTED -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " begins the muster — gathering and driving to the pen"), true);
            case NOT_TRAINED -> ctx.getSource().sendFailure(
                    Component.literal("Dog has not learned Muster"));
            case NO_PEN -> ctx.getSource().sendFailure(
                    Component.literal("No pen bound — bind a point first with /gooddog courier bind"));
            case ALREADY_MUSTERING -> ctx.getSource().sendFailure(
                    Component.literal("Dog is already mustering"));
        }
        return r == Muster.Result.STARTED ? 1 : 0;
    }

    private static int musterStop(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        if (Muster.stop(dog)) {
            ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " abandons the muster"), true);
            return 1;
        }
        ctx.getSource().sendFailure(Component.literal("Dog is not mustering"));
        return 0;
    }

    // --- Ritual layer (§5 step 7): howl ----------------------------------------

    private static int packHowl(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        Wolf dog = getDog(ctx);
        RitualLayer.HowlResult r = RitualLayer.tryHowl(dog);
        switch (r) {
            case HOWLED -> ctx.getSource().sendSuccess(() -> Component.literal(
                    dog.getName().getString() + " howls — the pack scatters the threats"), true);
            case NOT_TRAINED -> ctx.getSource().sendFailure(Component.literal(
                    "Dog has no story-tier skill (Take Hold / Muster / Lead Home)"));
            case NO_PACK_STAR -> ctx.getSource().sendFailure(Component.literal(
                    "Pack howl needs 2+ ★ dogs in your party"));
            case ON_COOLDOWN -> ctx.getSource().sendFailure(Component.literal(
                    "Pack howl is on cooldown (30 s between howls)"));
        }
        return r == RitualLayer.HowlResult.HOWLED ? 1 : 0;
    }

    private GoodDogCommands() {}
}
