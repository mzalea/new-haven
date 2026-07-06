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
    private static final boolean SQUARE_SCAN = "square".equalsIgnoreCase(System.getenv("SCAN_SHAPE"));
    private static final int RES = 64;               // blocks between samples
    private static final int SURFACE_QUART_Y = 16;   // y=64 in quart coords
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

        Map<String, Integer> biomeCounts = new HashMap<>();
        int cellsInCircle = 0;
        int oceanCells = 0;

        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int bx = (i - r) * RES;
                int bz = (j - r) * RES;
                if (!SQUARE_SCAN && (long) bx * bx + (long) bz * bz > (long) RADIUS * RADIUS) continue;
                Holder<Biome> biome = biomeSource.getNoiseBiome(bx >> 2, SURFACE_QUART_Y, bz >> 2, sampler);
                String name = biome.unwrapKey().map(k -> k.location().toString()).orElse("unknown");
                biomeName[i][j] = name;
                ocean[i][j] = biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN);
                deepOcean[i][j] = biome.is(BiomeTags.IS_DEEP_OCEAN);
                biomeCounts.merge(name, 1, Integer::sum);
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

        Path dir = server.getServerDirectory().resolve("scan-results");
        Files.createDirectories(dir);
        Path file = dir.resolve(seed + ".json");
        Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(out));

        System.out.println("SCANNER_COMPLETE:" + seed);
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
