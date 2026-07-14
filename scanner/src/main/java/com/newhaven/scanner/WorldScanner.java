package com.newhaven.scanner;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Samples the overworld's biome noise on a 64-block grid within a 5000-block radius
 * of the origin, flood-fills land blobs, and writes a geography summary JSON.
 * Never generates or saves chunks — it queries the biome source directly.
 */
public final class WorldScanner {

    private static final int RADIUS = intEnv("SCAN_RADIUS", 5000);          // blocks
    private static final int CENTER_X = intEnv("CENTER_X", 0);              // scan-center world X
    private static final int CENTER_Z = intEnv("CENTER_Z", 0);             // scan-center world Z
    private static final boolean SQUARE_SCAN = "square".equalsIgnoreCase(System.getenv("SCAN_SHAPE"));
    private static final int RES = 64;               // blocks between samples
    private static final long CONTINENT_MIN_BLOCKS = 500_000;
    private static final long ISLAND_NOISE_FLOOR_BLOCKS = 8_192;
    private static final int ISLAND_RANGE = 2_000;
    private static final int DEEP_OCEAN_RANGE = 1_000;
    private static final int VARIETY_RANGE = 1_500;

    private WorldScanner() {}

    /** One-shot: scan the seed the server actually booted with, then the caller halts. */
    public static void scan(MinecraftServer server) throws IOException {
        ServerLevel level = server.overworld();
        BiomeSource biomeSource = level.getChunkSource().getGenerator().getBiomeSource();
        Climate.Sampler sampler = level.getChunkSource().randomState().sampler();
        sampleAndWrite(server, level.getSeed(), biomeSource, sampler);
    }

    /**
     * Warm mode: scan an ARBITRARY seed on an already-loaded server. Because the
     * overworld biome source is {@code minecraft:multi_noise} (a seed-independent
     * climate→biome map), the seed enters only through the noise RandomState — so we
     * rebuild just the sampler and reuse everything else. No world/chunks created.
     */
    public static void scanSeed(MinecraftServer server, long seed) throws IOException {
        NoiseBasedChunkGenerator gen =
                (NoiseBasedChunkGenerator) server.overworld().getChunkSource().getGenerator();
        NoiseGeneratorSettings settings = gen.generatorSettings().value();
        HolderGetter<NormalNoise.NoiseParameters> noise =
                server.registryAccess().lookupOrThrow(Registries.NOISE);
        RandomState state = RandomState.create(settings, noise, seed);
        sampleAndWrite(server, seed, gen.getBiomeSource(), state.sampler());
    }

    private static void sampleAndWrite(MinecraftServer server, long seed,
            BiomeSource biomeSource, Climate.Sampler sampler) throws IOException {
        System.out.println("SCANNER_START:" + seed);

        int r = RADIUS / RES;               // grid radius in cells
        int n = 2 * r + 1;                  // grid side length
        // Per-cell data; cells outside the radius circle stay unset (biome == null).
        String[][] biomeName = new String[n][n];
        boolean[][] ocean = new boolean[n][n];
        boolean[][] deepOcean = new boolean[n][n];
        int[][] tBand = new int[n][n];        // 0..4 frozen/cold/temperate/warm/hot; -1 = unset
        for (int[] row : tBand) java.util.Arrays.fill(row, -1);
        int[][] surfHeight = new int[n][n];   // estimated surface block-Y; 0 = unset

        Map<String, Integer> biomeCounts = new HashMap<>();
        Map<String, Integer> biomeColor = new HashMap<>();   // biome name -> display rgb
        Set<String> undergroundBiomes = new HashSet<>();     // cave-layer biomes under land cells
        Set<String> fineBiomes = new HashSet<>();            // 21-block subsamples over high terrain
        int cellsInCircle = 0;
        int oceanCells = 0;

        // Depth is linear in Y with the same slope everywhere (a clamped Y gradient
        // plus a 2D terrain offset), so measure the slope once and reuse it — every
        // column then needs only one climate sample to locate its surface.
        double dc0 = Climate.unquantizeCoord(sampler.sample(CENTER_X >> 2, 0, CENTER_Z >> 2).depth());
        double dc128 = Climate.unquantizeCoord(sampler.sample(CENTER_X >> 2, 32, CENTER_Z >> 2).depth());
        double depthSlope = (dc128 - dc0) / 128.0;

        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int dx = (i - r) * RES;
                int dz = (j - r) * RES;
                if (!SQUARE_SCAN && (long) dx * dx + (long) dz * dz > (long) RADIUS * RADIUS) continue;
                int bx = CENTER_X + dx;
                int bz = CENTER_Z + dz;
                Climate.TargetPoint tp = sampler.sample(bx >> 2, 0, bz >> 2);
                int surfY = surfaceYFromDepth(Climate.unquantizeCoord(tp.depth()), depthSlope);
                // Sample land slightly ABOVE the estimated surface: the estimate ignores
                // the 3D jaggedness noise, and landing inside rock reads cave biomes where
                // peaks belong. Slightly negative depth still resolves to surface biomes.
                int sampleY = surfY > 64 ? Math.min(319, surfY + 16) : 64;
                Holder<Biome> biome = biomeSource.getNoiseBiome(bx >> 2, sampleY >> 2, bz >> 2, sampler);
                String name = biome.unwrapKey().map(k -> k.location().toString()).orElse("unknown");
                biomeName[i][j] = name;
                tBand[i][j] = temperatureBand(tp);
                surfHeight[i][j] = surfY;
                ocean[i][j] = biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN);
                deepOcean[i][j] = biome.is(BiomeTags.IS_DEEP_OCEAN);
                biomeCounts.merge(name, 1, Integer::sum);
                if (!biomeColor.containsKey(name)) {
                    biomeColor.put(name, displayColor(biome.value(), ocean[i][j]));
                }
                if (!ocean[i][j]) {
                    int cy = Math.max(-40, surfY - 60);
                    biomeSource.getNoiseBiome(bx >> 2, cy >> 2, bz >> 2, sampler)
                            .unwrapKey().ifPresent(k -> undergroundBiomes.add(k.location().toString()));
                    // Sparse bedrock-layer pass for the deepest biomes (deep_dark etc.).
                    if (((i + j) & 3) == 0) {
                        biomeSource.getNoiseBiome(bx >> 2, -52 >> 2, bz >> 2, sampler)
                                .unwrapKey().ifPresent(k -> undergroundBiomes.add(k.location().toString()));
                    }
                    // Fine pass over high terrain: mountain-core biomes (peaks,
                    // alpine, *_highlands) occupy patches narrower than one
                    // 64-block cell, so subsample high cells at 21-block spacing.
                    if (surfY >= 144) {
                        for (int fx = -21; fx <= 21; fx += 21) {
                            for (int fz = -21; fz <= 21; fz += 21) {
                                if (fx == 0 && fz == 0) continue;
                                int sx = bx + fx, sz = bz + fz;
                                Climate.TargetPoint ftp = sampler.sample(sx >> 2, 0, sz >> 2);
                                int fy = surfaceYFromDepth(Climate.unquantizeCoord(ftp.depth()), depthSlope);
                                int fSampleY = fy > 64 ? Math.min(319, fy + 16) : 64;
                                biomeSource.getNoiseBiome(sx >> 2, fSampleY >> 2, sz >> 2, sampler)
                                        .unwrapKey().ifPresent(k -> fineBiomes.add(k.location().toString()));
                            }
                        }
                    }
                }
                cellsInCircle++;
                if (ocean[i][j]) oceanCells++;
            }
        }

        // Flood-fill non-ocean cells into land blobs (4-connectivity).
        int[][] blobId = new int[n][n];
        for (int[] row : blobId) java.util.Arrays.fill(row, -1);
        List<Blob> blobs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (biomeName[i][j] == null || ocean[i][j] || blobId[i][j] != -1) continue;
                Blob blob = new Blob(blobs.size());
                blobs.add(blob);
                ArrayDeque<int[]> queue = new ArrayDeque<>();
                queue.add(new int[]{i, j});
                blobId[i][j] = blob.id;
                while (!queue.isEmpty()) {
                    int[] c = queue.poll();
                    blob.cells++;
                    double dist = cellDist(c[0], c[1], r);
                    blob.minDist = Math.min(blob.minDist, dist);
                    if (c[0] == r && c[1] == r) blob.containsOrigin = true;
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        int ni = c[0] + d[0], nj = c[1] + d[1];
                        if (ni < 0 || nj < 0 || ni >= n || nj >= n) continue;
                        if (biomeName[ni][nj] == null || ocean[ni][nj] || blobId[ni][nj] != -1) continue;
                        blobId[ni][nj] = blob.id;
                        queue.add(new int[]{ni, nj});
                    }
                }
            }
        }
        long cellArea = (long) RES * RES;
        blobs.removeIf(b -> b.cells * cellArea < ISLAND_NOISE_FLOOR_BLOCKS);
        blobs.sort(Comparator.comparingLong((Blob b) -> b.cells).reversed());

        // Origin-centric metrics.
        double nearestOcean = Double.MAX_VALUE;
        double nearestIsland = Double.MAX_VALUE;
        boolean deepOceanNear = false;
        Set<String> varietyBiomes = new HashSet<>();
        int landCells = 0, coastalLandCells = 0;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (biomeName[i][j] == null) continue;
                double dist = cellDist(i, j, r);
                if (ocean[i][j]) {
                    nearestOcean = Math.min(nearestOcean, dist);
                    if (deepOcean[i][j] && dist <= DEEP_OCEAN_RANGE) deepOceanNear = true;
                } else {
                    landCells++;
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        int ni = i + d[0], nj = j + d[1];
                        if (ni >= 0 && nj >= 0 && ni < n && nj < n
                                && biomeName[ni][nj] != null && ocean[ni][nj]) {
                            coastalLandCells++;
                            break;
                        }
                    }
                }
                if (dist <= VARIETY_RANGE) varietyBiomes.add(biomeName[i][j]);
            }
        }

        Blob originBlob = null;
        int islandCount = 0, islandsWithin = 0;
        for (Blob b : blobs) {
            b.sizeBlocks = b.cells * cellArea;
            b.isContinent = b.sizeBlocks >= CONTINENT_MIN_BLOCKS;
            if (b.containsOrigin) originBlob = b;
            if (!b.isContinent) {
                islandCount++;
                if (b.minDist <= ISLAND_RANGE) islandsWithin++;
                if (!b.containsOrigin) nearestIsland = Math.min(nearestIsland, b.minDist);
            }
        }

        String spawnBiome = biomeName[r][r] != null ? biomeName[r][r] : "unknown";

        JsonObject out = new JsonObject();
        out.addProperty("seed", seed);
        out.addProperty("scan_radius", RADIUS);
        out.addProperty("scan_shape", SQUARE_SCAN ? "square" : "circle");
        out.addProperty("resolution", RES);
        out.addProperty("ocean_percent", round1(100.0 * oceanCells / cellsInCircle));
        out.addProperty("nearest_ocean_blocks", nearestOcean == Double.MAX_VALUE ? -1 : (int) nearestOcean);
        out.addProperty("spawn_is_continent", originBlob != null && originBlob.isContinent);
        out.addProperty("spawn_biome", spawnBiome);
        out.addProperty("island_count", islandCount);
        out.addProperty("islands_within_2000", islandsWithin);
        out.addProperty("nearest_island_blocks", nearestIsland == Double.MAX_VALUE ? -1 : (int) nearestIsland);
        out.addProperty("coastline_score", landCells == 0 ? 0.0 : round2((double) coastalLandCells / landCells));
        out.addProperty("deep_ocean_near_spawn", deepOceanNear);
        out.addProperty("biome_variety_1500", varietyBiomes.size());

        JsonArray blobArr = new JsonArray();
        for (Blob b : blobs) {
            JsonObject bo = new JsonObject();
            bo.addProperty("size_blocks", b.sizeBlocks);
            bo.addProperty("is_continent", b.isContinent);
            bo.addProperty("contains_origin", b.containsOrigin);
            bo.addProperty("min_dist_to_origin", (int) b.minDist);
            blobArr.add(bo);
        }
        out.add("blobs", blobArr);

        JsonObject topBiomes = new JsonObject();
        final int total = cellsInCircle;
        biomeCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(10)
                .forEach(e -> topBiomes.addProperty(e.getKey(), round1(100.0 * e.getValue() / total)));
        out.add("top_biomes", topBiomes);

        // Every biome this world CAN generate anywhere (the coverage denominator).
        JsonArray possible = new JsonArray();
        biomeSource.possibleBiomes().stream()
                .map(h -> h.unwrapKey().map(k -> k.location().toString()).orElse("unknown"))
                .distinct().sorted().forEach(possible::add);
        out.addProperty("possible_biome_count", possible.size());
        out.add("possible_biomes", possible);

        // Cave-layer biomes seen ~60 blocks under land cells; they generate but
        // never appear in the surface biome_grid, so coverage counts them from here.
        JsonArray underground = new JsonArray();
        undergroundBiomes.stream().sorted().forEach(underground::add);
        out.add("underground_biomes", underground);

        // Biomes seen only by the high-terrain fine pass: real, but in patches
        // smaller than one 64-block cell, so the main grid can miss them.
        JsonArray fine = new JsonArray();
        fineBiomes.stream().sorted().forEach(fine::add);
        out.add("fine_biomes", fine);

        JsonObject grid = new JsonObject();
        grid.addProperty("side", n);
        grid.addProperty("legend", "space=outside,D=deep_ocean,O=ocean,C=coast,L=land");
        JsonArray rows = new JsonArray();
        for (int j = 0; j < n; j++) {
            StringBuilder row = new StringBuilder(n);
            for (int i = 0; i < n; i++) {
                if (biomeName[i][j] == null) {
                    row.append(' ');
                } else if (deepOcean[i][j]) {
                    row.append('D');
                } else if (ocean[i][j]) {
                    row.append('O');
                } else if (isCoastalLand(i, j, n, biomeName, ocean)) {
                    row.append('C');
                } else {
                    row.append('L');
                }
            }
            rows.add(row.toString());
        }
        grid.add("rows", rows);
        out.add("grid", grid);

        // Climate grid: same cells, colored by temperature band (frozen..hot) split
        // ocean/land. Lowercase = ocean band, uppercase = land band. This is the
        // seeded temperature field the temperature.json controls drive.
        JsonObject climate = new JsonObject();
        climate.addProperty("side", n);
        climate.addProperty("legend",
                "space=outside,fcowh=ocean_frozen..hot,FCTWH=land_frozen..hot");
        String oceanBand = "fcowh";
        String landBand = "FCTWH";
        JsonArray crows = new JsonArray();
        for (int j = 0; j < n; j++) {
            StringBuilder row = new StringBuilder(n);
            for (int i = 0; i < n; i++) {
                int b = tBand[i][j];
                if (biomeName[i][j] == null || b < 0) {
                    row.append(' ');
                } else if (ocean[i][j]) {
                    row.append(oceanBand.charAt(b));
                } else {
                    row.append(landBand.charAt(b));
                }
            }
            crows.add(row.toString());
        }
        climate.add("rows", crows);
        out.add("climate_grid", climate);

        // Biome grid: the actual per-cell biome, each mapped to a legend char, with
        // the char->name legend and a name->#rrggbb color map (the biome's own grass
        // / foliage / water color). This is exactly the biome that will generate.
        String pool = "0123456789abcdefghijklmnopqrstuvwxyz"
                + "ABCDEFGHIJKLMNOPQRSTUVWXYZ!#$%&()*+,-./:;<=>?@[]^_`{|}~";
        List<String> names = new ArrayList<>(biomeCounts.keySet());
        names.sort(Comparator.comparingInt((String s) -> biomeCounts.get(s)).reversed());
        Map<String, Character> nameChar = new HashMap<>();
        JsonObject bLegend = new JsonObject();
        JsonObject bColors = new JsonObject();
        for (int k = 0; k < names.size(); k++) {
            char ch = pool.charAt(Math.min(k, pool.length() - 1));
            nameChar.put(names.get(k), ch);
            bLegend.addProperty(String.valueOf(ch), names.get(k));
            bColors.addProperty(names.get(k), String.format("#%06x", biomeColor.getOrDefault(names.get(k), 0xff00ff) & 0xffffff));
        }
        JsonObject biomeGrid = new JsonObject();
        biomeGrid.addProperty("side", n);
        biomeGrid.add("legend", bLegend);
        biomeGrid.add("colors", bColors);
        JsonArray brows = new JsonArray();
        for (int j = 0; j < n; j++) {
            StringBuilder row = new StringBuilder(n);
            for (int i = 0; i < n; i++) {
                Character ch = biomeName[i][j] == null ? null : nameChar.get(biomeName[i][j]);
                row.append(ch == null ? ' ' : ch);
            }
            brows.add(row.toString());
        }
        biomeGrid.add("rows", brows);
        out.add("biome_grid", biomeGrid);

        // Height grid: estimated surface Y per cell in 8-block steps above sea level,
        // one base-36 char per cell ('0' = y 64..71, 'z' = y 344+; ' ' = outside).
        JsonObject heightGrid = new JsonObject();
        heightGrid.addProperty("side", n);
        heightGrid.addProperty("legend", "char c: surface y = 64 + 8*value36(c); space=outside");
        JsonArray hrows = new JsonArray();
        for (int j = 0; j < n; j++) {
            StringBuilder row = new StringBuilder(n);
            for (int i = 0; i < n; i++) {
                if (biomeName[i][j] == null) {
                    row.append(' ');
                } else {
                    int step = Math.max(0, Math.min(35, (surfHeight[i][j] - 64) / 8));
                    row.append(Character.forDigit(step, 36));
                }
            }
            hrows.add(row.toString());
        }
        heightGrid.add("rows", hrows);
        out.add("height_grid", heightGrid);

        Path dir = server.getServerDirectory().resolve("scan-results");
        Files.createDirectories(dir);
        Path file = dir.resolve(seed + ".json");
        Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(out));

        System.out.println("SCANNER_COMPLETE:" + seed);
    }

    /**
     * The biome's own display color: water color for ocean cells, else the grass
     * override, else foliage override, else a temperature-derived green/tan so
     * land biomes without overrides still read sensibly.
     */
    private static int displayColor(Biome biome, boolean isOcean) {
        var fx = biome.getSpecialEffects();
        if (isOcean) return fx.getWaterColor();
        return fx.getGrassColorOverride()
                .orElseGet(() -> fx.getFoliageColorOverride()
                        .orElseGet(() -> landFallback(biome.getBaseTemperature())));
    }

    /** Rough green→tan→arid ramp for land biomes that define no grass/foliage color. */
    private static int landFallback(float baseTemp) {
        if (baseTemp < 0.15f) return 0x8fb87a;   // cool green
        if (baseTemp < 0.5f)  return 0x91bd59;   // temperate green
        if (baseTemp < 0.9f)  return 0xbfb755;   // dry grass
        return 0xd9a04b;                          // arid tan
    }

    /**
     * Estimated surface block-Y for a column: the depth==0 crossing of the linear
     * depth parameter, from its value at y=0 and the (global) per-block slope.
     * Clamped to sea level so ocean columns keep sampling at y=64, where ocean
     * biomes resolve.
     */
    private static int surfaceYFromDepth(double depthAtY0, double slopePerBlock) {
        if (slopePerBlock >= 0) return 64;   // unexpected router shape: fall back to sea level
        int y = (int) Math.round(-depthAtY0 / slopePerBlock);
        return Math.max(64, Math.min(319, y));
    }

    /**
     * Temperature band 0..4 (frozen/cold/temperate/warm/hot) from a sampled climate
     * point, using vanilla's temperature-parameter cut points. Temperature is
     * Y-independent here (the pack's temperature density function has y_scale 0).
     */
    private static int temperatureBand(Climate.TargetPoint tp) {
        double t = Climate.unquantizeCoord(tp.temperature());
        if (t < -0.45) return 0;
        if (t < -0.15) return 1;
        if (t < 0.2) return 2;
        if (t < 0.55) return 3;
        return 4;
    }

    /** Euclidean block distance from grid cell (i,j) to the origin cell (r,r). */
    private static double cellDist(int i, int j, int r) {
        double dx = (i - r) * (double) RES;
        double dz = (j - r) * (double) RES;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static double round1(double v) { return Math.round(v * 10.0) / 10.0; }
    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }

    private static int intEnv(String name, int fallback) {
        String raw = System.getenv(name);
        if (raw == null || raw.isBlank()) return fallback;
        return Integer.parseInt(raw);
    }

    private static boolean isCoastalLand(int i, int j, int n, String[][] biomeName, boolean[][] ocean) {
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            int ni = i + d[0], nj = j + d[1];
            if (ni >= 0 && nj >= 0 && ni < n && nj < n
                    && biomeName[ni][nj] != null && ocean[ni][nj]) {
                return true;
            }
        }
        return false;
    }

    private static final class Blob {
        final int id;
        long cells = 0;
        long sizeBlocks = 0;
        boolean isContinent = false;
        boolean containsOrigin = false;
        double minDist = Double.MAX_VALUE;

        Blob(int id) { this.id = id; }
    }
}
