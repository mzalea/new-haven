package com.newhaven.core;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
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
 *   /repopcal clearwild &lt;radius&gt;          kill WILD land animals in radius (protected animals spared)
 *   /repopcal seed &lt;radius&gt; [chance]      run the real seed pass over loaded chunks, then census
 *   /repopcal report &lt;radius&gt;             census by mob category + species (also a prod health check)
 * </pre>
 *
 * {@code clearwild} exists so a naturally-generated world (beta) can mimic prod's Chunky-empty
 * chunks; it spares anything persistent, named, tamed, leashed, saddled, or carrying a passenger.
 */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class RepopCalibrationCommands {

    /** The self-populating categories reported alongside CREATURE for density work. */
    private static final MobCategory[] REPORT_CATEGORIES = {
            MobCategory.CREATURE, MobCategory.AMBIENT, MobCategory.WATER_CREATURE, MobCategory.WATER_AMBIENT};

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
                .then(Commands.literal("seed")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 16))
                                .executes(ctx -> seed(ctx, NewHavenCoreConfig.REPOP_SPAWN_CHANCE.get()))
                                .then(Commands.argument("chance", DoubleArgumentType.doubleArg(0.0, 1.0))
                                        .executes(ctx -> seed(ctx, DoubleArgumentType.getDouble(ctx, "chance"))))))
                .then(Commands.literal("report")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 16))
                                .executes(RepopCalibrationCommands::report))));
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
        sb.append("[repopcal] ").append(biomeId(biome))
                .append(" @ ").append(surface.getX()).append(',').append(surface.getZ())
                .append(" | creature_probability=").append(settings.getCreatureProbability());
        List<MobSpawnSettings.SpawnerData> spawners = settings.getMobs(MobCategory.CREATURE).unwrap();
        if (spawners.isEmpty()) {
            sb.append("\n  CREATURE spawn list: EMPTY");
            sb.append(biome.is(WildlifeRepopulation.REPOPULATE_LIVESTOCK)
                    ? " (in #repopulate_livestock — supplement fires here)"
                    : " (NOT in #repopulate_livestock — nothing will seed here)");
        } else {
            for (MobSpawnSettings.SpawnerData data : spawners) {
                sb.append("\n  ").append(EntityType.getKey(data.type))
                        .append(" w=").append(data.getWeight().asInt())
                        .append(" pack ").append(data.minCount).append('-').append(data.maxCount);
            }
        }
        reply(source, sb.toString());
        return 1;
    }

    // ------------------------------------------------------------------ sim

    /**
     * Replays the selection math of {@code NaturalSpawner.spawnMobsForChunkGeneration} (the
     * geometric creature-probability loop over the weighted list) under our cozy-sparse chance
     * gate, with no placement checks and no world mutation. An upper bound on real seeding —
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
            while (random.nextFloat() < probability) {
                var picked = weighted.getRandom(random);
                if (picked.isEmpty()) {
                    break;
                }
                MobSpawnSettings.SpawnerData data = picked.get();
                int pack = data.minCount + random.nextInt(1 + data.maxCount - data.minCount);
                inChunk += pack;
                species.merge(EntityType.getKey(data.type).toString(), pack, Integer::sum);
            }
            if (inChunk > 0) {
                occupied++;
            }
            total += inChunk;
        }

        long grandTotal = Math.max(1, total);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("[repopcal] sim %s chance=%.2f over %d chunks (selection only, upper bound)",
                biomeId(biome), chance, chunks));
        sb.append(String.format("%n  occupied %d/%d (%.0f%%) | avg %.2f/chunk | avg %.2f/occupied-chunk",
                occupied, chunks, 100.0 * occupied / chunks, (double) total / chunks,
                occupied == 0 ? 0.0 : (double) total / occupied));
        species.forEach((id, n) -> sb.append(String.format("%n  %s %d (%.0f%%)", id, n, 100.0 * n / grandTotal)));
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
        reply(source, String.format("[repopcal] clearwild r=%d: removed %d wild land animals"
                + " (persistent/named/tamed/leashed/saddled/ridden spared)", radius, removed));
        return removed;
    }

    /** Discard wild CREATUREs in the chunk radius; anything a player plausibly owns is spared. */
    public static int clearWild(ServerLevel level, ChunkPos center, int radius) {
        List<Mob> wild = level.getEntitiesOfClass(Mob.class, chunkRadiusBox(level, center, radius),
                m -> m.getType().getCategory() == MobCategory.CREATURE && isWild(m));
        wild.forEach(Entity::discard);
        return wild.size();
    }

    /** True only for an animal no player has touched — the ones a prod-mimic reset may delete. */
    public static boolean isWild(Mob mob) {
        if (mob.isPersistenceRequired() || mob.hasCustomName() || mob.isLeashed() || mob.isVehicle()) {
            return false;
        }
        if (mob instanceof TamableAnimal tamable && tamable.isTame()) {
            return false;
        }
        if (mob instanceof AbstractHorse horse && horse.isTamed()) {
            return false;
        }
        return !(mob instanceof Saddleable saddleable) || !saddleable.isSaddled();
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
        String header = String.format("[repopcal] seed r=%d chance=%.2f: fired on %d of %d loaded chunks (%dx%d area)",
                radius, chance, fired, loaded, side, side);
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
        reply(source, String.format("[repopcal] report r=%d%n", radius) + census(level, center, radius));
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
        sb.append(String.format("  chunks %d/%d loaded", loadedChunks.size(), total * total));
        for (MobCategory category : REPORT_CATEGORIES) {
            Map<String, Integer> species = new TreeMap<>();
            int count = 0;
            for (Mob mob : mobs) {
                if (mob.getType().getCategory() == category) {
                    count++;
                    species.merge(EntityType.getKey(mob.getType()).toString(), 1, Integer::sum);
                }
            }
            sb.append(String.format("%n  %s %d (%.2f/chunk", category.getName(), count,
                    loadedChunks.isEmpty() ? 0.0 : (double) count / loadedChunks.size()));
            if (category == MobCategory.CREATURE && !loadedChunks.isEmpty()) {
                sb.append(String.format(", %.0f%% chunks empty", 100.0 * emptyOfCreatures / loadedChunks.size()));
            }
            sb.append(')');
            if (!species.isEmpty()) {
                sb.append(": ");
                sb.append(String.join(", ",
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

    private static void reply(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
