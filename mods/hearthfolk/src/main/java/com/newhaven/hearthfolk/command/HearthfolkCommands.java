package com.newhaven.hearthfolk.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.EnvironmentSurvey;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.resident.BedPairingPass;
import com.newhaven.hearthfolk.resident.Resident;
import com.newhaven.hearthfolk.resident.ResidentCensus;
import com.newhaven.hearthfolk.role.butcher.ButcherWork;
import com.newhaven.hearthfolk.role.farmer.FarmPlan;
import com.newhaven.hearthfolk.role.farmer.FarmSnapshot;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.StockTables;
import com.newhaven.hearthfolk.role.farmer.FarmWork;
import com.newhaven.hearthfolk.role.farmer.SeasonBridge;
import com.newhaven.hearthfolk.role.shepherd.FlockSurvey;
import com.newhaven.hearthfolk.role.shepherd.ShepherdBreeding;
import com.newhaven.hearthfolk.role.shepherd.ShepherdPlan;
import com.newhaven.hearthfolk.role.shepherd.ShepherdSnapshot;
import com.newhaven.hearthfolk.role.shepherd.ShepherdWork;
import com.newhaven.hearthfolk.shop.OfferSpec;
import com.newhaven.hearthfolk.shop.VillageShop;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Server-side debug/inspection commands (op level 2) — the RCON smoke test's
 * window into the stores model, since RCON cannot open a trading screen. Not
 * player-facing UX; plain server-only commands, fine under Law 6.
 *
 * <pre>
 *   /hearthfolk stores                     stores + treasury of the village here
 *   /hearthfolk stores add &lt;item&gt; &lt;count&gt;  debug-stock the village stores
 *   /hearthfolk simulate &lt;days&gt;            run the ledger forward (debug survey)
 *   /hearthfolk offers &lt;villager&gt;          rebuild + print a villager's offers
 *   /hearthfolk trade &lt;villager&gt; &lt;index&gt;   force-complete one offer (real
 *                                          notifyTrade → TradeWithVillagerEvent)
 * </pre>
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class HearthfolkCommands {

    /** Fixed debug survey for {@code simulate}: one farmer, one mouth, good land. */
    private static final EnvironmentSurvey DEBUG_SURVEY = new EnvironmentSurvey(64, 1, 1);

    private HearthfolkCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("hearthfolk")
                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("stores")
                        .executes(ctx -> reportStores(ctx.getSource()))
                        .then(Commands.literal("add")
                                .then(Commands.argument("item", ItemArgument.item(event.getBuildContext()))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                                .executes(HearthfolkCommands::addToStores)))))
                .then(Commands.literal("simulate")
                        .then(Commands.argument("days", IntegerArgumentType.integer(1, 10000))
                                .executes(HearthfolkCommands::simulateDays)))
                .then(Commands.literal("offers")
                        .then(Commands.argument("villager", EntityArgument.entity())
                                .executes(HearthfolkCommands::reportOffers)))
                .then(Commands.literal("trade")
                        .then(Commands.argument("villager", EntityArgument.entity())
                                .then(Commands.argument("index", IntegerArgumentType.integer(0))
                                        .executes(HearthfolkCommands::forceTrade))))
                .then(Commands.literal("carry")
                        .then(Commands.argument("villager", EntityArgument.entity())
                                .then(Commands.argument("item", ItemArgument.item(event.getBuildContext()))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                                .executes(HearthfolkCommands::carry)))))
                .then(Commands.literal("work")
                        .then(Commands.argument("villager", EntityArgument.entity())
                                .executes(HearthfolkCommands::runWork)))
                .then(Commands.literal("cook")
                        .executes(HearthfolkCommands::runCookDay))
                .then(Commands.literal("fish")
                        .then(Commands.argument("villager", EntityArgument.entity())
                                .executes(HearthfolkCommands::runFish)))
                .then(Commands.literal("shepherd")
                        .then(Commands.argument("villager", EntityArgument.entity())
                                .executes(HearthfolkCommands::runShepherd)))
                .then(Commands.literal("roster")
                        .executes(ctx -> reportRoster(ctx.getSource())))
                .then(Commands.literal("census")
                        .executes(ctx -> runCensus(ctx.getSource())))
                .then(Commands.literal("pair")
                        .executes(ctx -> runPairing(ctx.getSource())));
        event.getDispatcher().register(root);
    }

    // --- stores ------------------------------------------------------------

    private static int reportStores(CommandSourceStack source) {
        Village village = villageAt(source);
        if (village == null) {
            return 0;
        }
        StringBuilder items = new StringBuilder();
        for (Map.Entry<String, Integer> e : village.stores().view().entrySet()) {
            if (items.length() > 0) {
                items.append(", ");
            }
            items.append(e.getKey()).append('=').append(e.getValue());
        }
        reply(source, String.format(
                "village %s tier=%s treasury=%d buyBudget=%d day=%d stores total=%d: %s",
                shortId(village), village.economy().tier(), village.economy().treasury(),
                village.buyBudgetToday(LedgerConfig.DEFAULT), village.economy().lastSimulatedDay(),
                village.stores().total(), items.length() == 0 ? "(empty)" : items));
        return 1;
    }

    private static int addToStores(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Village village = villageAt(source);
        if (village == null) {
            return 0;
        }
        Item item = ItemArgument.getItem(ctx, "item").getItem();
        int count = IntegerArgumentType.getInteger(ctx, "count");
        String itemId = BuiltInRegistries.ITEM.getKey(item).toString();
        village.depositToStores(itemId, count);
        VillageRegistry.get(source.getLevel()).setDirty();
        reply(source, String.format("added %dx %s; stores total=%d",
                count, itemId, village.stores().total()));
        return count;
    }

    private static int simulateDays(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        Village village = villageAt(source);
        if (village == null) {
            return 0;
        }
        int days = IntegerArgumentType.getInteger(ctx, "days");
        long targetDay = village.economy().lastSimulatedDay() + days;
        village.reconcileTo(targetDay, DEBUG_SURVEY, Season.SPRING, LedgerConfig.DEFAULT,
                StockTables.sells(RoleInstaller.FARMER.getPath()));
        VillageRegistry.get(source.getLevel()).setDirty();
        reply(source, String.format("simulated %d day(s): day=%d treasury=%d stores total=%d",
                days, village.economy().lastSimulatedDay(), village.economy().treasury(),
                village.stores().total()));
        return days;
    }

    // --- offers + trades -----------------------------------------------------

    private static int reportOffers(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Villager villager = villagerArg(ctx);
        if (villager == null) {
            return 0;
        }
        List<OfferSpec> specs = VillageShop.refreshOffers(source.getLevel(), villager);
        reply(source, "offers rebuilt: " + specs.size());
        for (int i = 0; i < specs.size(); i++) {
            OfferSpec spec = specs.get(i);
            reply(source, String.format("offer %d: %s %dx %s for %d emerald(s), uses %d",
                    i, spec.buy() ? "buys" : "sells",
                    spec.batchSize(), spec.itemId(), spec.emeraldCost(), spec.uses()));
        }
        return specs.size();
    }

    private static int forceTrade(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        Villager villager = villagerArg(ctx);
        if (villager == null) {
            return 0;
        }
        int index = IntegerArgumentType.getInteger(ctx, "index");
        VillageShop.refreshOffers(level, villager);
        MerchantOffers offers = villager.getOffers();
        if (index >= offers.size()) {
            source.sendFailure(Component.literal(
                    "[hearthfolk] no offer " + index + " (villager has " + offers.size() + ")"));
            return 0;
        }
        Village village = VillageRegistry.get(level)
                .findContaining(villager.blockPosition()).orElse(null);
        if (village == null) {
            source.sendFailure(Component.literal("[hearthfolk] villager is in no village"));
            return 0;
        }

        // Complete the trade through the real vanilla/NeoForge path so
        // TradeHooks does the stores/treasury work, exactly as a player would.
        MerchantOffer offer = offers.get(index);
        villager.setTradingPlayer(FakePlayerFactory.getMinecraft(level));
        try {
            villager.notifyTrade(offer);
        } finally {
            villager.setTradingPlayer(null);
        }

        // For a buy offer the crop is the cost slot (result is emeralds); for a
        // sell it's the result. Report the crop's stores count either way.
        boolean isBuy = offer.getResult().is(Items.EMERALD);
        Item traded = (isBuy ? offer.getCostA() : offer.getResult()).getItem();
        String itemId = BuiltInRegistries.ITEM.getKey(traded).toString();
        reply(source, String.format("traded offer %d (%s): stores %s=%d treasury=%d",
                index, isBuy ? "buy" : "sell",
                itemId, village.stores().count(itemId), village.economy().treasury()));
        return 1;
    }

    // --- work theater --------------------------------------------------------

    /** Debug-load a villager's personal inventory (for the deposit smoke). */
    private static int carry(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Villager villager = villagerArg(ctx);
        if (villager == null) {
            return 0;
        }
        Item item = ItemArgument.getItem(ctx, "item").getItem();
        int count = IntegerArgumentType.getInteger(ctx, "count");
        ItemStack leftover = villager.getInventory().addItem(new ItemStack(item, count));
        int added = count - leftover.getCount();
        reply(source, String.format("carried %dx %s; sellables ready to deposit=%d",
                added, BuiltInRegistries.ITEM.getKey(item), FarmWork.carriedSellables(villager)));
        return added;
    }

    /**
     * Run one WORK evaluation for a villager, bypassing the hibernation
     * proximity gate (RCON has no player entity). Reports the {@link FarmPlan}
     * action and the deposit effect — the window into the §4.1.2 work beat.
     */
    private static int runWork(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        Villager villager = villagerArg(ctx);
        if (villager == null) {
            return 0;
        }
        Village village = VillageRegistry.get(level)
                .findContaining(villager.blockPosition()).orElse(null);
        if (village == null) {
            source.sendFailure(Component.literal("[hearthfolk] villager is in no village"));
            return 0;
        }
        Season season = SeasonBridge.current(level);
        FarmSnapshot snapshot = FarmWork.snapshot(villager, level, season);
        FarmPlan.Action action = FarmPlan.next(snapshot);
        int deposited = FarmWork.run(villager, village, action);
        if (deposited > 0) {
            VillageRegistry.get(level).setDirty();
        }
        reply(source, String.format(
                "work band=%s season=%s action=%s deposited=%d stores total=%d",
                snapshot.band(), season, action, deposited, village.stores().total()));
        return deposited;
    }

    /**
     * Run one Butcher cook-day against the village here, bypassing the theater
     * and its proximity gate (RCON has no player entity) — the window into the
     * §5.1.2 stores-consuming conversion. Same closed form the wake reconcile
     * uses, for one butcher-day.
     */
    private static int runCookDay(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        Village village = villageAt(source);
        if (village == null) {
            return 0;
        }
        Season season = SeasonBridge.current(source.getLevel());
        int cooked = ButcherWork.resolveAsleepDays(village, season, 1, 1);
        if (cooked > 0) {
            VillageRegistry.get(source.getLevel()).setDirty();
        }
        reply(source, String.format("cooked %d dish(es) season=%s stores total=%d",
                cooked, season, village.stores().total()));
        return cooked;
    }

    /**
     * Locate the Fisher's spot and roll one catch into inventory, bypassing the
     * proximity gate and the fishing timer — the RCON window into the §4.2.2
     * Fisher beat, since RCON has no player to trip the hibernation bubble and
     * cannot watch the particle stagecraft.
     */
    private static int runFish(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        Villager villager = villagerArg(ctx);
        if (villager == null) {
            return 0;
        }
        Village village = VillageRegistry.get(level)
                .findContaining(villager.blockPosition()).orElse(null);
        if (village == null) {
            source.sendFailure(Component.literal("[hearthfolk] villager is in no village"));
            return 0;
        }
        var spot = com.newhaven.hearthfolk.role.fisher.LocateFishingSpot.find(level, village);
        if (spot.isEmpty()) {
            reply(source, "no fishing spot within the leash — inland/no-water village, catch is zero");
            return 0;
        }
        var bob = spot.get().bob();
        var loot = com.newhaven.hearthfolk.role.fisher.FisherGoFish.rollFishLoot(level,
                new net.minecraft.world.phys.Vec3(bob.getX() + 0.5, bob.getY(), bob.getZ() + 0.5));
        int caught = 0;
        for (ItemStack s : loot) {
            if (!s.isEmpty()) {
                caught += s.getCount();
                villager.getInventory().addItem(s);
            }
        }
        reply(source, String.format("spot=%s (%s) caught=%d carried=%d",
                spot.get().stand().toShortString(), spot.get().dock() ? "dock" : "shore",
                caught, com.newhaven.hearthfolk.role.fisher.FishWork.carriedCatch(villager)));
        return caught;
    }

    /**
     * Run one Shepherd flock beat for a villager, bypassing the hibernation
     * proximity gate and the driver's shear/breed cooldowns (RCON has no player
     * entity). Surveys the flock in the leash (detecting a fence pen if present),
     * evaluates the {@link ShepherdPlan}, and executes the shear/breed/deposit
     * effect — the RCON window into the §5.2 flock loop.
     */
    private static int runShepherd(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        Villager villager = villagerArg(ctx);
        if (villager == null) {
            return 0;
        }
        Village village = VillageRegistry.get(level)
                .findContaining(villager.blockPosition()).orElse(null);
        if (village == null) {
            source.sendFailure(Component.literal("[hearthfolk] villager is in no village"));
            return 0;
        }
        Season season = SeasonBridge.current(level);
        BlockPos jobSite = villager.blockPosition();
        FlockSurvey.Flock flock = FlockSurvey.scan(level, jobSite, 16,
                FlockSurvey.detectPen(level, jobSite, FlockSurvey.PEN_MAX_RADIUS));
        ShepherdSnapshot snapshot = ShepherdWork.snapshot(villager, level, season, flock);
        ShepherdPlan.Action action = ShepherdPlan.next(snapshot);

        String effect;
        boolean dirty = false;
        switch (action) {
            case SHEAR_FLOCK -> {
                int wool = ShepherdWork.shearNearest(villager, flock, level);
                dirty = wool > 0;
                effect = "sheared wool=" + wool;
            }
            case TEND_FLOCK -> {
                boolean bred = ShepherdWork.tryBreed(villager, village, flock, level, season,
                        ShepherdBreeding.DEFAULT_CAP);
                dirty = bred;
                effect = "bred=" + bred + " feed=" + village.stores().count("minecraft:wheat");
            }
            case DEPOSIT -> {
                int deposited = ShepherdWork.deposit(villager, village);
                dirty = deposited > 0;
                effect = "deposited=" + deposited;
            }
            default -> effect = "(no economy effect)";
        }
        if (dirty) {
            VillageRegistry.get(level).setDirty();
        }
        reply(source, String.format(
                "shepherd band=%s season=%s flock=%d penned=%b action=%s %s stores total=%d",
                snapshot.band(), season, flock.count(), flock.penned(), action, effect,
                village.stores().total()));
        return dirty ? 1 : 0;
    }

    // --- residents -------------------------------------------------------------

    /** Print the village roster here — the RCON window into the residents design §1. */
    private static int reportRoster(CommandSourceStack source) {
        Village village = villageAt(source);
        if (village == null) {
            return 0;
        }
        List<Resident> residents = village.roster().all();
        reply(source, String.format("village %s roster: %d resident(s), lastCensusDay=%d",
                shortId(village), residents.size(), village.lastCensusDay()));
        for (Resident resident : residents) {
            reply(source, ResidentCensus.describe(resident));
        }
        return residents.size();
    }

    /**
     * Force one census over the village here, bypassing the dawn gate and the
     * hibernation bubble (RCON has no player entity) — the window into the §3
     * synchronization pass.
     */
    private static int runCensus(CommandSourceStack source) {
        Village village = villageAt(source);
        if (village == null) {
            return 0;
        }
        int actions = ResidentCensus.run(source.getLevel(), village);
        reply(source, String.format("census over %d resident(s): %d corrective action(s)",
                village.roster().count(), actions));
        return actions;
    }

    /**
     * Force one home-pairing pass over the village here, bypassing the nightly
     * gate — the window into the §5 bed-nearest-job reconciliation. Reports the
     * mean bed→job distance before and after (the pairing quality metric).
     */
    private static int runPairing(CommandSourceStack source) {
        Village village = villageAt(source);
        if (village == null) {
            return 0;
        }
        String before = meanDistance(village);
        int moves = BedPairingPass.run(source.getLevel(), village);
        reply(source, String.format(
                "pairing over %d resident(s): %d re-paired, mean bed->job %s -> %s",
                village.roster().count(), moves, before, meanDistance(village)));
        return moves;
    }

    private static String meanDistance(Village village) {
        return BedPairingPass.meanBedToJobDistance(village)
                .map(d -> String.format("%.1f", d)).orElse("n/a");
    }

    // --- helpers -------------------------------------------------------------

    @javax.annotation.Nullable
    private static Village villageAt(CommandSourceStack source) {
        BlockPos pos = BlockPos.containing(source.getPosition());
        Village village = VillageRegistry.get(source.getLevel()).findContaining(pos).orElse(null);
        if (village == null) {
            source.sendFailure(Component.literal("[hearthfolk] no village at " + pos.toShortString()));
        }
        return village;
    }

    @javax.annotation.Nullable
    private static Villager villagerArg(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(ctx, "villager");
        if (entity instanceof Villager villager) {
            return villager;
        }
        ctx.getSource().sendFailure(Component.literal("[hearthfolk] target is not a villager"));
        return null;
    }

    private static String shortId(Village village) {
        return village.id().toString().substring(0, 8);
    }

    private static void reply(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal("[hearthfolk] " + message), false);
    }
}
