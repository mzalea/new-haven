package com.newhaven.core;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Op-only calibration / inspection commands for wildlife repopulation — the measured window into
 * "how alive does this biome feel". Acts at the caller's position (players in-world, or the console
 * via {@code execute positioned X Y Z run repopcal ...}), with knobs as arguments so a calibration
 * sweep never touches config or restarts the server.
 *
 * <pre>
 *   /repopcal biome                       biome here + its runtime CREATURE spawn list
 *   /repopcal sim &lt;chunks&gt; [chance]       Monte-Carlo the seed math for this biome (no world change)
 *   /repopcal claim &lt;radius&gt;              mark land animals as player-owned so purges spare them
 *   /repopcal unclaim &lt;radius&gt;            release a prior claim back to wild
 *   /repopcal clearwild &lt;radius&gt;          kill WILD land animals in radius (protected/claimed spared)
 *   /repopcal seed &lt;radius&gt; [chance]      run the real seed pass over loaded chunks, then census
 *   /repopcal report &lt;radius&gt;             census by mob category + species (also a prod health check)
 *   /repopcal chance [value]              show, or LIVE-set, spawn_chance — no restart needed
 *   /repopcal version [n]                 show, or LIVE-set, ruleset_version — bumping re-arms attempts
 *   /repopcal cap [&lt;cat&gt; &lt;n&gt;]              calibration-only passive thinning caps (automatic path is inert)
 *   /repopcal reset &lt;radius&gt;              re-arm first-visits + retry singleton adds (calibration redo)
 *   /repopcal purge &lt;radius&gt;              on-demand version-reset: wipe + reseed UNCLAIMED chunks NOW (one area)
 *   /repopcal resetall [bump|&lt;n&gt;]          LIVE world-wide reset: arm every unclaimed chunk to wipe+reseed on load
 *   /repopcal enforce [on|off]           LIVE continuous density enforcement: cap each category per unclaimed chunk
 *   /repopcal authority [on|off]         LIVE spawn authority: veto natural spawns not in the biome's ruleset
 *   /repopcal ruleset                     show the hot-reloadable wildlife ruleset (biomes owned; /reload applies edits)
 *   /repopcal exportruleset               write the current live spawn tables as a ruleset datapack (all categories)
 *   /repopcal dumpall                     write EVERY biome's CREATURE spawn table to the log file
 * </pre>
 *
 * <p>Every command's output is also appended (plain-text, colors stripped) to {@code repopcal.log} in
 * the server directory, so a calibration session leaves a readable transcript. {@code chance} and
 * {@code version} write the live {@link NewHavenCoreConfig} values so a density sweep needs no restart.
 *
 * <p>{@code clearwild} exists so a naturally-generated world (beta) can mimic prod's Chunky-empty
 * chunks; it spares anything claimed, persistent, named, tamed, leashed, saddled, or carrying a
 * passenger. Run {@code /repopcal claim} over a player's pen first to protect an unnamed herd that
 * the heuristics alone would treat as wild — the intended "protect players, purge the rest, re-seed
 * and evaluate" loop for iterating on the wildlife ruleset.
 */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class RepopCalibrationCommands {

    /** The self-populating categories reported alongside CREATURE for density work. */
    private static final MobCategory[] REPORT_CATEGORIES = {
            MobCategory.CREATURE, MobCategory.AMBIENT, MobCategory.WATER_CREATURE, MobCategory.WATER_AMBIENT};

    // Legacy §-code palette. colorize() parses these into real Components (so colors render on any
    // client), and stripColors() removes them for the plain-text repopcal.log transcript.
    private static final String H = "§"    + "6"; // header / title  (gold)
    private static final String N = "§"    + "f"; // number / value  (white)
    private static final String L = "§"    + "7"; // label           (gray)
    private static final String GOOD = "§" + "a"; // high / good     (green)
    private static final String WARN = "§" + "e"; // mid             (yellow)
    private static final String BAD = "§"  + "c"; // low / empty     (red)
    private static final String ACC = "§"  + "b"; // entity / accent (aqua)
    private static final DateTimeFormatter LOG_TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private RepopCalibrationCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("repopcal")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("biome")
                        .executes(RepopCalibrationCommands::biome))
                .then(Commands.literal("sim")
                        .then(Commands.argument("chunks", IntegerArgumentType.integer(1, 1_000_000))
                                .executes(ctx -> sim(ctx, NewHavenCoreConfig.REPOP_SPAWN_CHANCE.get()))
                                .then(Commands.argument("chance", DoubleArgumentType.doubleArg(0.0, 1.0))
                                        .executes(ctx -> sim(ctx, DoubleArgumentType.getDouble(ctx, "chance"))))))
                .then(Commands.literal("clearwild")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 16))
                                .executes(RepopCalibrationCommands::clearWildCommand)))
                .then(Commands.literal("claim")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 16))
                                .executes(ctx -> setClaimCommand(ctx, true))))
                .then(Commands.literal("unclaim")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 16))
                                .executes(ctx -> setClaimCommand(ctx, false))))
                .then(Commands.literal("seed")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 16))
                                .executes(ctx -> seed(ctx, NewHavenCoreConfig.REPOP_SPAWN_CHANCE.get()))
                                .then(Commands.argument("chance", DoubleArgumentType.doubleArg(0.0, 1.0))
                                        .executes(ctx -> seed(ctx, DoubleArgumentType.getDouble(ctx, "chance"))))))
                .then(Commands.literal("report")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 16))
                                .executes(RepopCalibrationCommands::report)))
                .then(Commands.literal("chance")
                        .executes(ctx -> showChance(ctx))
                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0.0, 1.0))
                                .executes(RepopCalibrationCommands::setChance)))
                .then(Commands.literal("version")
                        .executes(ctx -> showVersion(ctx))
                        .then(Commands.argument("n", IntegerArgumentType.integer(0, 1_000_000))
                                .executes(RepopCalibrationCommands::setVersion)))
                .then(Commands.literal("cap")
                        .executes(RepopCalibrationCommands::showCaps)
                        .then(Commands.literal("watercreature")
                                .then(Commands.argument("n", IntegerArgumentType.integer(0, 64))
                                        .executes(ctx -> setCap(ctx, MobCategory.WATER_CREATURE))))
                        .then(Commands.literal("waterambient")
                                .then(Commands.argument("n", IntegerArgumentType.integer(0, 64))
                                        .executes(ctx -> setCap(ctx, MobCategory.WATER_AMBIENT))))
                        .then(Commands.literal("ambient")
                                .then(Commands.argument("n", IntegerArgumentType.integer(0, 64))
                                        .executes(ctx -> setCap(ctx, MobCategory.AMBIENT)))))
                .then(Commands.literal("reset")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 16))
                                .executes(RepopCalibrationCommands::reset)))
                .then(Commands.literal("purge")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 16))
                                .executes(RepopCalibrationCommands::purge)))
                .then(Commands.literal("resetall")
                        .executes(RepopCalibrationCommands::showResetAll)
                        .then(Commands.literal("bump")
                                .executes(RepopCalibrationCommands::bumpResetAll))
                        .then(Commands.argument("n", IntegerArgumentType.integer(0, 1_000_000))
                                .executes(RepopCalibrationCommands::setResetAll)))
                .then(Commands.literal("enforce")
                        .executes(RepopCalibrationCommands::showEnforce)
                        .then(Commands.literal("on").executes(ctx -> setEnforce(ctx, true)))
                        .then(Commands.literal("off").executes(ctx -> setEnforce(ctx, false))))
                .then(Commands.literal("authority")
                        .executes(RepopCalibrationCommands::showAuthority)
                        .then(Commands.literal("on").executes(ctx -> setAuthority(ctx, true)))
                        .then(Commands.literal("off").executes(ctx -> setAuthority(ctx, false))))
                .then(Commands.literal("ruleset")
                        .executes(RepopCalibrationCommands::showRuleset))
                .then(Commands.literal("exportruleset")
                        .executes(RepopCalibrationCommands::exportRuleset))
                .then(Commands.literal("dumpall")
                        .executes(RepopCalibrationCommands::dumpAll)));
    }

    /**
     * Show what the hot-reloadable wildlife ruleset currently governs, and whether the biome underfoot
     * is owned by it. The ruleset re-applies on every {@code /reload}, so this is how you confirm a
     * datapack edit took without a restart.
     */
    private static int showRuleset(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        Holder<Biome> biome = level.getBiome(BlockPos.containing(source.getPosition()));
        String here = com.newhaven.core.wildlife.WildlifeRulesetBridge.biomeId(biome);
        StringBuilder sb = new StringBuilder(H + com.newhaven.core.wildlife.WildlifeRuleset.summary()
                + L + ".  Here: " + ACC + here);
        boolean any = false;
        for (String cat : new String[] {"creature", "water_ambient", "water_creature"}) {
            var spawns = here == null ? null : com.newhaven.core.wildlife.WildlifeRuleset.spawns(here, cat);
            if (spawns == null) {
                continue;
            }
            any = true;
            sb.append("\n  ").append(GOOD).append(cat).append(L).append(" (ruleset):");
            for (var e : spawns) {
                sb.append("\n    ").append(ACC).append(e.entity()).append(L).append(" w=").append(N)
                        .append(e.weight()).append(L).append(" pack ").append(N).append(e.min())
                        .append('-').append(e.max());
            }
        }
        sb.append("\n").append(L).append(any ? "OWNED by ruleset" : WARN + "not governed — vanilla tables")
                .append(L).append(" (edit data/newhaven_core/wildlife/*.json then /reload — no restart)");
        reply(source, sb.toString());
        return 1;
    }

    // ------------------------------------------------------------------ live knobs

    private static int showChance(CommandContext<CommandSourceStack> ctx) {
        reply(ctx.getSource(), H + "spawn_chance " + N + fmt2(NewHavenCoreConfig.REPOP_SPAWN_CHANCE.get())
                + L + " (set live: /repopcal chance <0..1>)");
        return 1;
    }

    private static int setChance(CommandContext<CommandSourceStack> ctx) {
        double value = DoubleArgumentType.getDouble(ctx, "value");
        double old = NewHavenCoreConfig.REPOP_SPAWN_CHANCE.get();
        NewHavenCoreConfig.REPOP_SPAWN_CHANCE.set(value); // live, in-memory; no restart
        reply(ctx.getSource(), GOOD + "spawn_chance " + N + fmt2(old) + GOOD + " → " + N + fmt2(value)
                + L + " (live now; walk fresh terrain or /repopcal reset to retry explored chunks)");
        return 1;
    }

    private static int showVersion(CommandContext<CommandSourceStack> ctx) {
        reply(ctx.getSource(), H + "ruleset_version " + N + NewHavenCoreConfig.REPOP_VERSION.get()
                + L + " (bump to re-arm add-only attempts on next real-player return)");
        return 1;
    }

    private static int setVersion(CommandContext<CommandSourceStack> ctx) {
        int n = IntegerArgumentType.getInteger(ctx, "n");
        int old = NewHavenCoreConfig.REPOP_VERSION.get();
        NewHavenCoreConfig.REPOP_VERSION.set(n); // live
        reply(ctx.getSource(), GOOD + "ruleset_version " + N + old + GOOD + " → " + N + n
                + L + " (every chunk with a lower stamp gets an add-only attempt on return)");
        return 1;
    }

    /** The live per-chunk thinning cap for a self-populating category, or null if that category isn't thinned. */
    private static ModConfigSpec.IntValue capFor(MobCategory category) {
        return switch (category) {
            case WATER_CREATURE -> NewHavenCoreConfig.REPOP_CAP_WATER_CREATURE;
            case WATER_AMBIENT -> NewHavenCoreConfig.REPOP_CAP_WATER_AMBIENT;
            case AMBIENT -> NewHavenCoreConfig.REPOP_CAP_AMBIENT;
            default -> null;
        };
    }

    private static int showCaps(CommandContext<CommandSourceStack> ctx) {
        boolean on = NewHavenCoreConfig.REPOP_THIN_PASSIVE_ENABLED.get();
        reply(ctx.getSource(), H + "calibration-only passive thinning " + (on ? GOOD + "ON" : BAD + "OFF")
                + L + "  caps/chunk: " + ACC + "water_creature " + N + NewHavenCoreConfig.REPOP_CAP_WATER_CREATURE.get()
                + L + ", " + ACC + "water_ambient " + N + NewHavenCoreConfig.REPOP_CAP_WATER_AMBIENT.get()
                + L + ", " + ACC + "ambient " + N + NewHavenCoreConfig.REPOP_CAP_AMBIENT.get()
                + L + " (automatic recovery never reads these caps)");
        return 1;
    }

    private static int setCap(CommandContext<CommandSourceStack> ctx, MobCategory category) {
        int n = IntegerArgumentType.getInteger(ctx, "n");
        ModConfigSpec.IntValue cap = capFor(category);
        int old = cap.get();
        cap.set(n); // live, in-memory; no restart
        reply(ctx.getSource(), GOOD + category.getName() + " cap " + N + old + GOOD + " → " + N + n
                + L + " (calibration-only; automatic recovery never thins)");
        return 1;
    }

    // ------------------------------------------------------------------ reset (local re-arm + singleton retry)

    private static int reset(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        int radius = IntegerArgumentType.getInteger(ctx, "radius");
        ChunkPos center = new ChunkPos(BlockPos.containing(source.getPosition()));
        double chance = NewHavenCoreConfig.REPOP_SPAWN_CHANCE.get();

        int loaded = 0;
        int fired = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ChunkPos cpos = new ChunkPos(center.x + dx, center.z + dz);
                if (!level.hasChunk(cpos.x, cpos.z)) {
                    continue;
                }
                loaded++;
                // Re-arm the first-visit stamp, then run the same add-only singleton attempt now.
                level.getChunk(cpos.x, cpos.z).setData(NewHavenCoreAttachments.CHUNK_REPOP_VERSION, 0);
                if (WildlifeRepopulation.repopulate(level, cpos, chance)) {
                    fired++;
                }
            }
        }
        int side = 2 * radius + 1;
        String header = ACC + "reset " + L + "r=" + N + radius + L + " chance=" + N + fmt2(chance)
                + L + ": re-armed " + N + loaded + L + " chunks, attempted " + N + fired
                + L + " (" + side + "x" + side + " area)";
        level.getServer().execute(() -> reply(source, header + "\n" + census(level, center, radius)));
        return fired;
    }

    // ------------------------------------------------------------------ purge (on-demand version-reset, one area)

    /**
     * The manual, radius-scoped equivalent of the automatic {@code reset_version} wipe: for each loaded
     * chunk in range that is NOT OPAC-claimed, clear its WILD land + water animals (owned and
     * player-engaged animals are always spared — the same {@link #isWild} predicate the automatic path
     * uses) and immediately reseed under the current ruleset. An OPAC-claimed chunk is skipped whole, so
     * claimed land and everything on it is untouched. Unlike the config bump this ignores the per-chunk
     * reset stamp entirely, so it fires here-and-now regardless of {@code reset_version}, letting an op
     * trial the reset on demand without arming the whole world or a restart.
     */
    private static int purge(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        int radius = IntegerArgumentType.getInteger(ctx, "radius");
        ChunkPos center = new ChunkPos(BlockPos.containing(source.getPosition()));
        double chance = NewHavenCoreConfig.REPOP_SPAWN_CHANCE.get();
        boolean water = NewHavenCoreConfig.REPOP_WATER_ENABLED.get();

        int purged = 0;
        int claimedSkipped = 0;
        int removed = 0;
        int reseeded = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ChunkPos cpos = new ChunkPos(center.x + dx, center.z + dz);
                if (!level.hasChunk(cpos.x, cpos.z)) {
                    continue;
                }
                if (OpacBridge.isChunkClaimed(level, cpos)) {
                    claimedSkipped++;
                    continue;
                }
                purged++;
                removed += clearWild(level, cpos, 0) + clearWildWater(level, cpos, 0);
                if (WildlifeRepopulation.repopulate(level, cpos, chance)) {
                    reseeded++;
                }
                if (water) {
                    WildlifeRepopulation.repopulateWater(level, cpos, chance);
                }
            }
        }
        int side = 2 * radius + 1;
        String header = WARN + "purge " + L + "r=" + N + radius + L + " chance=" + N + fmt2(chance)
                + L + ": wiped " + N + purged + L + " unclaimed chunks (removed " + BAD + removed
                + L + " wild mobs, spared " + N + claimedSkipped + L + " claimed), reseeded " + N + reseeded
                + L + " (" + side + "x" + side + " area; claimed land + touched mobs untouched)";
        level.getServer().execute(() -> reply(source, header + "\n" + census(level, center, radius)));
        return purged;
    }

    // ------------------------------------------------------------------ resetall (live world-wide version reset)

    /**
     * Live control for the world-wide {@code reset_version}. Unlike {@link #purge} (one loaded area, now),
     * this arms the automatic reset across the ENTIRE world with no radius: every UNCLAIMED chunk is wiped
     * of its wild land + water animals and reseeded the next time it loads near a player, once per bump.
     * OPAC-claimed land and player-touched (engaged/owned) mobs are always spared. Sets the value in memory
     * so it takes effect immediately with no restart; {@code reset_version 0} is inert (add-only default).
     */
    private static int showResetAll(CommandContext<CommandSourceStack> ctx) {
        int v = NewHavenCoreConfig.REPOP_RESET_VERSION.get();
        String state = v == 0 ? BAD + "INERT" : GOOD + "ARMED";
        reply(ctx.getSource(), H + "reset_version " + N + v + L + " (" + state + L + "). "
                + L + "Run " + ACC + "/repopcal resetall bump " + L + "to reset every unclaimed chunk world-wide "
                + "on next load (claimed land + touched mobs spared); " + ACC + "resetall 0 " + L + "to disarm.");
        return v;
    }

    private static int bumpResetAll(CommandContext<CommandSourceStack> ctx) {
        int old = NewHavenCoreConfig.REPOP_RESET_VERSION.get();
        int next = old + 1;
        NewHavenCoreConfig.REPOP_RESET_VERSION.set(next); // live, in-memory; no restart
        reply(ctx.getSource(), GOOD + "reset_version " + N + old + GOOD + " → " + N + next
                + L + " (armed world-wide: every UNCLAIMED chunk is wiped + reseeded the next time it loads "
                + "near a player; claimed land + touched mobs spared; one-shot per chunk per bump)");
        return next;
    }

    private static int setResetAll(CommandContext<CommandSourceStack> ctx) {
        int n = IntegerArgumentType.getInteger(ctx, "n");
        int old = NewHavenCoreConfig.REPOP_RESET_VERSION.get();
        NewHavenCoreConfig.REPOP_RESET_VERSION.set(n); // live, in-memory; no restart
        String tail = n == 0
                ? L + " (INERT: automatic path is strictly add-only, nothing is wiped)"
                : L + " (armed world-wide: every UNCLAIMED chunk with a lower stamp is wiped + reseeded on "
                        + "next load; claimed land + touched mobs spared)";
        reply(ctx.getSource(), GOOD + "reset_version " + N + old + GOOD + " → " + N + n + tail);
        return n;
    }

    // ------------------------------------------------------------------ enforce (live density-cap toggle)

    /**
     * Continuous density enforcement: when on, every real visit to an unclaimed chunk thins each
     * category's WILD excess down to its per-chunk cap. Live toggle (in-memory), so it can be trialed on
     * a running server without a restart; the config default stays off for prod safety.
     */
    private static int showEnforce(CommandContext<CommandSourceStack> ctx) {
        boolean on = NewHavenCoreConfig.REPOP_ENFORCE_ENABLED.get();
        reply(ctx.getSource(), H + "density enforcement " + (on ? GOOD + "ON" : BAD + "OFF")
                + L + "  caps/chunk: " + ACC + "creature " + N + NewHavenCoreConfig.REPOP_ENFORCE_CAP_CREATURE.get()
                + L + ", " + ACC + "ambient " + N + NewHavenCoreConfig.REPOP_ENFORCE_CAP_AMBIENT.get()
                + L + ", " + ACC + "water_ambient " + N + NewHavenCoreConfig.REPOP_ENFORCE_CAP_WATER_AMBIENT.get()
                + L + ", " + ACC + "water_creature " + N + NewHavenCoreConfig.REPOP_ENFORCE_CAP_WATER_CREATURE.get()
                + L + " (unclaimed chunks; wild + unengaged only; needs ruleset_version > 0)");
        return on ? 1 : 0;
    }

    private static int setEnforce(CommandContext<CommandSourceStack> ctx, boolean on) {
        boolean old = NewHavenCoreConfig.REPOP_ENFORCE_ENABLED.get();
        NewHavenCoreConfig.REPOP_ENFORCE_ENABLED.set(on); // live, in-memory; no restart
        reply(ctx.getSource(), GOOD + "density enforcement " + N + (old ? "on" : "off") + GOOD + " → "
                + N + (on ? "on" : "off") + L + (on
                        ? " (each unclaimed chunk's wild categories trimmed to cap on every visit)"
                        : " (vanilla density unmanaged again; nothing thinned)"));
        return on ? 1 : 0;
    }

    // ------------------------------------------------------------------ authority (live spawn-veto toggle)

    /**
     * Spawn authority: when on, the ruleset owns WHAT spawns — a natural spawn of a species the biome's
     * ruleset does not list is vetoed (see {@link WildlifeSpawnAuthority}). Live toggle (in-memory), so
     * it can be trialed on a running server; the config default stays off for prod safety.
     */
    private static int showAuthority(CommandContext<CommandSourceStack> ctx) {
        boolean on = NewHavenCoreConfig.REPOP_SPAWN_AUTHORITY_ENABLED.get();
        reply(ctx.getSource(), H + "spawn authority " + (on ? GOOD + "ON" : BAD + "OFF")
                + L + " — natural spawns not listed in a governed biome's ruleset are "
                + (on ? "vetoed" : "allowed") + L + " (ruleset owns " + N
                + com.newhaven.core.wildlife.WildlifeRuleset.governedBiomeCount() + L + " biomes; edit + /reload)");
        return on ? 1 : 0;
    }

    private static int setAuthority(CommandContext<CommandSourceStack> ctx, boolean on) {
        boolean old = NewHavenCoreConfig.REPOP_SPAWN_AUTHORITY_ENABLED.get();
        NewHavenCoreConfig.REPOP_SPAWN_AUTHORITY_ENABLED.set(on); // live, in-memory; no restart
        reply(ctx.getSource(), GOOD + "spawn authority " + N + (old ? "on" : "off") + GOOD + " → "
                + N + (on ? "on" : "off") + L + (on
                        ? " (governed biomes now spawn only their ruleset species)"
                        : " (vanilla composition unmanaged again)"));
        return on ? 1 : 0;
    }

    // ------------------------------------------------------------------ biome

    private static int biome(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        BlockPos surface = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,
                BlockPos.containing(source.getPosition()));
        Holder<Biome> biome = level.getBiome(surface);
        MobSpawnSettings settings = biome.value().getMobSettings();

        StringBuilder sb = new StringBuilder();
        sb.append(H).append("biome ").append(N).append(biomeId(biome))
                .append(L).append(" @ ").append(N).append(surface.getX()).append(',').append(surface.getZ())
                .append(L).append("  creature_probability=").append(N).append(fmt2(settings.getCreatureProbability()));
        List<MobSpawnSettings.SpawnerData> spawners = settings.getMobs(MobCategory.CREATURE).unwrap();
        if (spawners.isEmpty()) {
            sb.append("\n  ").append(BAD).append("CREATURE spawn list EMPTY ")
                    .append(L).append("(automatic recovery cannot add a creature here)");
        } else {
            sb.append("\n").append(L).append("CREATURE spawn list:");
            for (MobSpawnSettings.SpawnerData data : spawners) {
                int w = data.getWeight().asInt();
                sb.append("\n  ").append(ACC).append(EntityType.getKey(data.type))
                        .append(L).append(" w=").append(wColor(w)).append(w)
                        .append(L).append(" pack ").append(N).append(data.minCount).append('-').append(data.maxCount);
            }
        }
        reply(source, sb.toString());
        return 1;
    }

    // ------------------------------------------------------------------ sim

    /**
     * Replays the singleton selection math under the cozy-sparse chance gate, with no placement
     * checks and no world mutation. An upper bound on real additions —
     * placement rejects some spots — but exact for composition and the occupancy split.
     */
    private static int sim(CommandContext<CommandSourceStack> ctx, double chance) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        int chunks = IntegerArgumentType.getInteger(ctx, "chunks");
        Holder<Biome> biome = level.getBiome(level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,
                BlockPos.containing(source.getPosition())));
        MobSpawnSettings settings = biome.value().getMobSettings();
        var weighted = settings.getMobs(MobCategory.CREATURE);
        float probability = settings.getCreatureProbability();
        RandomSource random = level.getRandom();

        Map<String, Integer> species = new TreeMap<>();
        int occupied = 0;
        long total = 0;
        for (int c = 0; c < chunks; c++) {
            if (random.nextDouble() >= chance) {
                continue;
            }
            int inChunk = 0;
            if (random.nextFloat() < probability) {
                var picked = weighted.getRandom(random);
                if (picked.isPresent()) {
                    MobSpawnSettings.SpawnerData data = picked.get();
                    inChunk = 1;
                    species.merge(EntityType.getKey(data.type).toString(), 1, Integer::sum);
                }
            }
            if (inChunk > 0) {
                occupied++;
            }
            total += inChunk;
        }

        long grandTotal = Math.max(1, total);
        StringBuilder sb = new StringBuilder();
        sb.append(H).append("sim ").append(N).append(biomeId(biome))
                .append(L).append(" chance=").append(N).append(fmt2(chance))
                .append(L).append(" over ").append(N).append(chunks).append(L).append(" chunks (upper bound)");
        sb.append(String.format("%n  " + L + "occupied " + N + "%d/%d " + L + "(" + N + "%.0f%%" + L
                        + ")  avg " + N + "%.2f" + L + "/chunk  avg " + N + "%.2f" + L + "/occupied",
                occupied, chunks, 100.0 * occupied / chunks, (double) total / chunks,
                occupied == 0 ? 0.0 : (double) total / occupied));
        species.forEach((id, n) -> sb.append(String.format(
                "%n  " + ACC + "%s " + N + "%d " + L + "(%.0f%%)", id, n, 100.0 * n / grandTotal)));
        reply(source, sb.toString());
        return 1;
    }

    // ------------------------------------------------------------------ clearwild

    private static int clearWildCommand(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        int radius = IntegerArgumentType.getInteger(ctx, "radius");
        ChunkPos center = new ChunkPos(BlockPos.containing(source.getPosition()));
        int removed = clearWild(level, center, radius);
        int removedWater = clearWildWater(level, center, radius);
        reply(source, WARN + "clearwild " + L + "r=" + N + radius + L + ": removed " + BAD + removed
                + L + " wild land animals + " + BAD + removedWater + L
                + " wild water mobs (claimed/persistent/named/tamed/leashed/saddled/ridden/bucketed spared)");
        return removed + removedWater;
    }

    /** Discard wild CREATUREs in the chunk radius; anything a player plausibly owns is spared. */
    public static int clearWild(ServerLevel level, ChunkPos center, int radius) {
        List<Mob> wild = level.getEntitiesOfClass(Mob.class, chunkRadiusBox(level, center, radius),
                m -> m.getType().getCategory() == MobCategory.CREATURE && isWild(m));
        wild.forEach(Entity::discard);
        return wild.size();
    }

    /**
     * The water counterpart of {@link #clearWild}: discard wild {@code WATER_AMBIENT} and
     * {@code WATER_CREATURE} mobs, including {@code REPOP_SEEDED} shoals (the seeded marker suppresses
     * natural despawn, never a purge). Additionally spares any mob with custom persistence — a
     * player-released bucketed fish carries {@code fromBucket}, not {@code PersistenceRequired}, so
     * {@link #isHardOwned} alone would delete a pond koi someone placed.
     */
    public static int clearWildWater(ServerLevel level, ChunkPos center, int radius) {
        List<Mob> wild = level.getEntitiesOfClass(Mob.class, chunkRadiusBox(level, center, radius),
                m -> {
                    MobCategory category = m.getType().getCategory();
                    return (category == MobCategory.WATER_AMBIENT || category == MobCategory.WATER_CREATURE)
                            && isWild(m) && !m.requiresCustomPersistence();
                });
        wild.forEach(Entity::discard);
        return wild.size();
    }

    /**
     * Thin one category's WILD population in a chunk down to {@code cap}, discarding the excess. Spares
     * exactly what {@link #clearWild}/{@link #clearWildWater} spare — owned, player-engaged, and (for
     * water) custom-persistence mobs — so enforcement never removes a player's animals or a placed koi.
     * Removes the newest-by-list excess (order is arbitrary); returns how many were discarded. Used by
     * the continuous density enforcement pass; also the building block a future op thin command could call.
     */
    public static int thinToCap(ServerLevel level, ChunkPos center, MobCategory category, int cap) {
        boolean water = category == MobCategory.WATER_AMBIENT || category == MobCategory.WATER_CREATURE;
        List<Mob> wild = level.getEntitiesOfClass(Mob.class, chunkRadiusBox(level, center, 0),
                m -> m.getType().getCategory() == category && isWild(m)
                        && (!water || !m.requiresCustomPersistence()));
        int excess = wild.size() - cap;
        if (excess <= 0) {
            return 0;
        }
        for (int i = 0; i < excess; i++) {
            wild.get(i).discard();
        }
        return excess;
    }

    /**
     * Dissolve herded hostile piles: keep at most {@code max} WILD {@code MONSTER}s within any {@code
     * radius}-block neighbourhood in the chunk, discarding the over-cap remainder. This is the despawn
     * half of the crowd cap — the spawn gate stops new accumulation, but "smack their feet" grinders also
     * work by physically pushing already-spawned hostiles into a pile (no new spawns), so an existing pile
     * must be thinned too. Spares owned/named hostiles ({@link #isWild}); {@code discard()} removes with no
     * death/drops. Cheap early-out when the chunk holds no pile; the O(n²) neighbourhood scan runs only on
     * a chunk that already exceeds {@code max} hostiles (the grinder case), and the loaded-mob cap bounds n.
     * Returns how many were discarded.
     */
    public static int thinCrowd(ServerLevel level, ChunkPos center, int radius, int max) {
        List<Mob> hostiles = level.getEntitiesOfClass(Mob.class, chunkRadiusBox(level, center, 0),
                m -> m.getType().getCategory() == MobCategory.MONSTER && isWild(m));
        if (hostiles.size() <= max) {
            return 0;
        }
        double r2 = (double) radius * radius;
        List<Mob> survivors = new ArrayList<>();
        int removed = 0;
        for (Mob m : hostiles) {
            long near = 0;
            for (Mob s : survivors) {
                if (s.distanceToSqr(m) <= r2) {
                    near++;
                }
            }
            if (near >= max) {
                m.discard();
                removed++;
            } else {
                survivors.add(m);
            }
        }
        return removed;
    }

    // ------------------------------------------------------------------ claim / unclaim

    private static int setClaimCommand(CommandContext<CommandSourceStack> ctx, boolean claimed) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        int radius = IntegerArgumentType.getInteger(ctx, "radius");
        ChunkPos center = new ChunkPos(BlockPos.containing(source.getPosition()));
        int changed = setClaimed(level, center, radius, claimed);
        if (claimed) {
            reply(source, GOOD + "claim " + L + "r=" + N + radius + L + ": protected " + GOOD + changed
                    + L + " land animals from wildlife purges (survives reload; /repopcal unclaim to release)");
        } else {
            reply(source, WARN + "unclaim " + L + "r=" + N + radius + L + ": released " + N + changed
                    + L + " land animals back to wild — a purge may now remove them");
        }
        return changed;
    }

    /**
     * Stamp (or clear) the durable {@code ANIMAL_CLAIMED} marker on every land animal in the chunk
     * radius, so a wildlife-tuning purge spares player stock. Only counts mobs whose claim state
     * actually changes. Claims exactly the CREATURE set that {@link #clearWild} would otherwise delete.
     */
    public static int setClaimed(ServerLevel level, ChunkPos center, int radius, boolean claimed) {
        List<Mob> creatures = level.getEntitiesOfClass(Mob.class, chunkRadiusBox(level, center, radius),
                m -> m.getType().getCategory() == MobCategory.CREATURE);
        int changed = 0;
        for (Mob mob : creatures) {
            if (mob.getData(NewHavenCoreAttachments.ANIMAL_CLAIMED) != claimed) {
                mob.setData(NewHavenCoreAttachments.ANIMAL_CLAIMED, claimed);
                changed++;
            }
        }
        return changed;
    }

    /**
     * The strong ownership signals — a clearly-owned animal that no purge, manual {@code clearwild} or
     * automatic reset, ever removes: persistence-flagged, named, leashed, ridden/carrying, tamed, or
     * saddled.
     */
    public static boolean isHardOwned(Mob mob) {
        if (mob.isPersistenceRequired() || mob.hasCustomName() || mob.isLeashed() || mob.isVehicle()) {
            return true;
        }
        if (mob instanceof TamableAnimal tamable && tamable.isTame()) {
            return true;
        }
        if (mob instanceof AbstractHorse horse && horse.isTamed()) {
            return true;
        }
        return mob instanceof Saddleable saddleable && saddleable.isSaddled();
    }

    /**
     * Engaged: a player has fed/bred/leashed/etc. this animal in the open (the {@link AnimalOwnershipEvents}
     * auto-claim marker). Both purges — the manual {@code clearwild} and the automatic version-bump
     * reset — spare it outright.
     */
    public static boolean isEngaged(Mob mob) {
        return mob.getData(NewHavenCoreAttachments.ANIMAL_CLAIMED);
    }

    /** True only for an animal no player has touched or owns — the ones a prod-mimic reset may delete. */
    public static boolean isWild(Mob mob) {
        return !isEngaged(mob) && !isHardOwned(mob);
    }

    // ------------------------------------------------------------------ seed

    private static int seed(CommandContext<CommandSourceStack> ctx, double chance) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        int radius = IntegerArgumentType.getInteger(ctx, "radius");
        ChunkPos center = new ChunkPos(BlockPos.containing(source.getPosition()));

        int loaded = 0;
        int fired = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ChunkPos cpos = new ChunkPos(center.x + dx, center.z + dz);
                if (!level.hasChunk(cpos.x, cpos.z)) {
                    continue;
                }
                loaded++;
                if (WildlifeRepopulation.repopulate(level, cpos, chance)) {
                    fired++;
                }
            }
        }

        int side = 2 * radius + 1;
        String header = H + "seed " + L + "r=" + N + radius + L + " chance=" + N + fmt2(chance)
                + L + ": fired on " + N + fired + L + " of " + N + loaded + L + " loaded chunks ("
                + side + "x" + side + " area)";
        // Spawned entities are queued by addFreshEntity — census only sees them next tick.
        level.getServer().execute(() ->
                reply(source, header + "\n" + census(level, center, radius)));
        return fired;
    }

    // ------------------------------------------------------------------ report

    private static int report(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        int radius = IntegerArgumentType.getInteger(ctx, "radius");
        ChunkPos center = new ChunkPos(BlockPos.containing(source.getPosition()));
        reply(source, H + "report " + L + "r=" + N + radius + "\n" + census(level, center, radius));
        return 1;
    }

    /** Per-category density + species table over the loaded chunks of the radius. */
    private static String census(ServerLevel level, ChunkPos center, int radius) {
        List<ChunkPos> loadedChunks = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ChunkPos cpos = new ChunkPos(center.x + dx, center.z + dz);
                if (level.hasChunk(cpos.x, cpos.z)) {
                    loadedChunks.add(cpos);
                }
            }
        }
        int emptyOfCreatures = 0;
        for (ChunkPos cpos : loadedChunks) {
            if (WildlifeRepopulation.countLandCreatures(level, cpos) == 0) {
                emptyOfCreatures++;
            }
        }

        List<Mob> mobs = level.getEntitiesOfClass(Mob.class, chunkRadiusBox(level, center, radius));
        StringBuilder sb = new StringBuilder();
        int total = 2 * radius + 1;
        sb.append("  ").append(L).append("chunks ").append(N).append(loadedChunks.size())
                .append(L).append('/').append(N).append(total * total).append(L).append(" loaded");
        for (MobCategory category : REPORT_CATEGORIES) {
            Map<String, Integer> species = new TreeMap<>();
            int count = 0;
            for (Mob mob : mobs) {
                if (mob.getType().getCategory() == category) {
                    count++;
                    species.merge(EntityType.getKey(mob.getType()).toString(), 1, Integer::sum);
                }
            }
            String catColor = category == MobCategory.CREATURE ? H : L;
            sb.append(String.format("%n  " + catColor + "%s " + N + "%d " + L + "(" + N + "%.2f" + L + "/chunk",
                    category.getName(), count,
                    loadedChunks.isEmpty() ? 0.0 : (double) count / loadedChunks.size()));
            if (category == MobCategory.CREATURE && !loadedChunks.isEmpty()) {
                double emptyPct = 100.0 * emptyOfCreatures / loadedChunks.size();
                sb.append(L).append(", ").append(emptyPct >= 50 ? BAD : WARN)
                        .append(String.format("%.0f%%", emptyPct)).append(L).append(" empty");
            }
            // Show the thinning cap for the self-populating categories, so a density read shows headroom.
            ModConfigSpec.IntValue cap = capFor(category);
            if (cap != null) {
                sb.append(L).append(", cap ").append(N).append(cap.get());
            }
            sb.append(L).append(')');
            if (!species.isEmpty()) {
                sb.append(L).append(": ").append(ACC);
                sb.append(String.join(L + ", " + ACC,
                        species.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).toList()));
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ shared

    private static AABB chunkRadiusBox(ServerLevel level, ChunkPos center, int radius) {
        return new AABB(
                (center.x - radius) << 4, level.getMinBuildHeight(), (center.z - radius) << 4,
                ((center.x + radius) << 4) + 16, level.getMaxBuildHeight(), ((center.z + radius) << 4) + 16);
    }

    private static String biomeId(Holder<Biome> biome) {
        return biome.unwrapKey().map(k -> k.location().toString()).orElse("?");
    }

    private static String fmt2(double d) {
        return String.format("%.2f", d);
    }

    /** Weight colour: green ≥10 (common), yellow 3-9, red <3 — so an underweighted species pops out. */
    private static String wColor(int weight) {
        if (weight >= 10) {
            return GOOD;
        }
        return weight >= 3 ? WARN : BAD;
    }

    // ------------------------------------------------------------------ dumpall

    /** Every non-monster spawn category — the whole passive ecology; monsters are out of scope. */
    private static final MobCategory[] CENSUS_CATEGORIES = {
            MobCategory.CREATURE, MobCategory.AMBIENT, MobCategory.AXOLOTLS,
            MobCategory.UNDERGROUND_WATER_CREATURE, MobCategory.WATER_CREATURE, MobCategory.WATER_AMBIENT};

    /** Categories the wildlife ruleset governs when exported — the full passive ecology plus monsters. */
    private static final MobCategory[] RULESET_CATEGORIES = {
            MobCategory.CREATURE, MobCategory.AMBIENT, MobCategory.WATER_AMBIENT,
            MobCategory.WATER_CREATURE, MobCategory.MONSTER};

    /**
     * Write every biome's merged spawn tables for all non-monster categories to {@code spawn-census.csv}
     * — the whole-pack passive-spawn census (vanilla + mods + datapacks), one row per biome/category/
     * species with its weight and pack size, plus the biome's creature probability. The before/after
     * baseline for the wildlife work; monsters are deliberately excluded.
     */
    private static int dumpAll(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        var biomeReg = source.getLevel().registryAccess().registryOrThrow(Registries.BIOME);

        // The biomes that actually generate in New Haven's overworld — pulled from the live, fully
        // configured biome source, so the census reflects the world players inhabit rather than every
        // registered biome (nether/end/unused mod biomes dilute the picture). Overworld only: wildlife
        // recovery is overworld-only, and it is where the farm-vs-wild balance is felt.
        Set<ResourceLocation> inWorld = new HashSet<>();
        source.getServer().overworld().getChunkSource().getGenerator().getBiomeSource()
                .possibleBiomes()
                .forEach(holder -> holder.unwrapKey().ifPresent(key -> inWorld.add(key.location())));

        List<String> rows = new ArrayList<>();
        int biomes = 0;
        for (var entry : biomeReg.entrySet()) {
            ResourceLocation id = entry.getKey().location();
            MobSpawnSettings settings = entry.getValue().getMobSettings();
            float prob = settings.getCreatureProbability();
            boolean generates = inWorld.contains(id);
            biomes++;
            for (MobCategory category : CENSUS_CATEGORIES) {
                for (MobSpawnSettings.SpawnerData d : settings.getMobs(category).unwrap()) {
                    rows.add(String.format("%s,%s,%s,%d,%d,%d,%.4f,%b",
                            id, category.getName(), EntityType.getKey(d.type),
                            d.getWeight().asInt(), d.minCount, d.maxCount, prob, generates));
                }
            }
        }
        rows.sort(null);
        rows.add(0, "biome,category,entity,weight,min,max,creature_probability,in_overworld");

        StringBuilder csv = new StringBuilder();
        rows.forEach(r -> csv.append(r).append('\n'));
        Path out = FMLPaths.GAMEDIR.get().resolve("spawn-census.csv");
        try {
            Files.writeString(out, csv.toString());
        } catch (java.io.IOException exception) {
            reply(source, BAD + "census write failed: " + N + exception.getMessage());
            return 0;
        }

        int dataRows = rows.size() - 1;
        reply(source, GOOD + "census " + L + "wrote " + N + biomes + L + " registered biomes ("
                + N + inWorld.size() + L + " generate in the overworld), " + N + dataRows
                + L + " spawn rows to " + N + "spawn-census.csv" + L + " — read it off the server disk.");
        return dataRows;
    }

    /**
     * Bootstrap the hot-reloadable wildlife ruleset: write one {@code wildlife/<ns>/<path>.json} per
     * overworld biome, capturing the LIVE spawn tables (vanilla + mods + biome-modifier datapacks) for
     * every governed category — creature, ambient, water_ambient, water_creature, monster. The output is
     * a drop-in datapack tree ({@code gamedir/wildlife-export/data/newhaven_core/wildlife/...}); ship it
     * as the mod's built-in ruleset (day-one identical to today) or edit + /reload it live. Repeat this
     * whenever the underlying tables change so the ruleset baseline stays honest.
     */
    private static int exportRuleset(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        var biomeReg = source.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        Set<ResourceLocation> inWorld = new HashSet<>();
        source.getServer().overworld().getChunkSource().getGenerator().getBiomeSource()
                .possibleBiomes()
                .forEach(holder -> holder.unwrapKey().ifPresent(key -> inWorld.add(key.location())));

        com.google.gson.Gson gson = new com.google.gson.GsonBuilder().setPrettyPrinting().create();
        Path base = FMLPaths.GAMEDIR.get().resolve("wildlife-export")
                .resolve("data").resolve("newhaven_core").resolve("wildlife");
        int written = 0;
        try {
            for (var entry : biomeReg.entrySet()) {
                ResourceLocation id = entry.getKey().location();
                if (!inWorld.contains(id)) {
                    continue;
                }
                MobSpawnSettings settings = entry.getValue().getMobSettings();
                com.google.gson.JsonObject cats = new com.google.gson.JsonObject();
                for (MobCategory category : RULESET_CATEGORIES) {
                    var mobs = settings.getMobs(category).unwrap();
                    if (mobs.isEmpty()) {
                        continue;
                    }
                    com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
                    for (MobSpawnSettings.SpawnerData d : mobs) {
                        com.google.gson.JsonObject row = new com.google.gson.JsonObject();
                        row.addProperty("entity", EntityType.getKey(d.type).toString());
                        row.addProperty("weight", d.getWeight().asInt());
                        row.addProperty("min", d.minCount);
                        row.addProperty("max", d.maxCount);
                        arr.add(row);
                    }
                    cats.add(category.getName(), arr);
                }
                com.google.gson.JsonObject root = new com.google.gson.JsonObject();
                root.addProperty("biome", id.toString());
                root.addProperty("creature_probability", Math.round(settings.getCreatureProbability() * 10000.0) / 10000.0);
                root.add("categories", cats);

                Path file = base.resolve(id.getNamespace()).resolve(id.getPath() + ".json");
                Files.createDirectories(file.getParent());
                Files.writeString(file, gson.toJson(root) + "\n");
                written++;
            }
        } catch (java.io.IOException exception) {
            reply(source, BAD + "ruleset export failed: " + N + exception.getMessage());
            return 0;
        }
        reply(source, GOOD + "exportruleset " + L + "wrote " + N + written + L + " biome files to "
                + N + "wildlife-export/data/newhaven_core/wildlife/" + L
                + " (all categories incl. monster; copy into the mod or an in-world datapack, then /reload).");
        return written;
    }

    // ------------------------------------------------------------------ output plumbing

    /** Send colourised feedback to the caller AND append a plain-text copy to repopcal.log. */
    private static void reply(CommandSourceStack source, String colored) {
        source.sendSuccess(() -> colorize(colored), false);
        logToFile(stripColors(colored));
    }

    /** Parse legacy §-codes into a real Component so colours render regardless of client handling. */
    private static Component colorize(String s) {
        MutableComponent out = Component.empty();
        Style style = Style.EMPTY;
        StringBuilder buf = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < s.length()) {
                if (buf.length() > 0) {
                    out.append(Component.literal(buf.toString()).setStyle(style));
                    buf.setLength(0);
                }
                ChatFormatting fmt = ChatFormatting.getByCode(Character.toLowerCase(s.charAt(++i)));
                if (fmt == ChatFormatting.RESET) {
                    style = Style.EMPTY;
                } else if (fmt != null) {
                    style = style.applyFormat(fmt);
                }
            } else {
                buf.append(c);
            }
        }
        if (buf.length() > 0) {
            out.append(Component.literal(buf.toString()).setStyle(style));
        }
        return out;
    }

    private static String stripColors(String s) {
        return s.replaceAll("§.", "");
    }

    private static void logToFile(String plain) {
        try {
            Path f = FMLPaths.GAMEDIR.get().resolve("repopcal.log");
            Files.writeString(f, "[" + LocalDateTime.now().format(LOG_TS) + "]\n" + plain + "\n\n",
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            // best-effort transcript; never fail a command over the log file
        }
    }
}
