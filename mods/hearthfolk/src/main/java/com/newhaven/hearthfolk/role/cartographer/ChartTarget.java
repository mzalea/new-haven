package com.newhaven.hearthfolk.role.cartographer;

/**
 * One sea-chart offer the Cartographer can sell (spec §5.5, behaviors §3.8): a
 * structure set to locate, its price, and how the resolved map is decorated and
 * named. The target list is data ({@code data/hearthfolk/chart_targets/*.json})
 * so the pack tunes wrecks/monuments/coastal sets without a mod rebuild — same
 * doctrine as the stock tables.
 *
 * <p>A pure, Minecraft-free value (ids are strings, validated for shape by
 * {@link ChartTargetCodec} and resolved against the registries only at
 * offer-build time by {@link SeaChartOffers} — the same split the stock tables
 * use). A tag that resolves to no structure (empty tag, or nothing within range)
 * simply omits the offer — never an error (environment contract, behaviors §1b).
 *
 * @param order        stable sort key so offers list in a deterministic order
 * @param structureTag the {@code namespace:path} of a structure tag this chart may point to
 * @param emeraldCost  the sell price in emeralds
 * @param tier         the distance band (sets the default search radius)
 * @param searchChunks the {@code /locate} radius in chunks (tier default unless overridden)
 * @param skipKnown    pass-through to {@code findNearestMapStructure}: skip already-generated structures
 * @param decoration   the {@code MapDecorationType} id stamped on the target
 * @param nameKey      the translation key for the map's item name
 */
public record ChartTarget(
        int order,
        String structureTag,
        int emeraldCost,
        DistanceTier tier,
        int searchChunks,
        boolean skipKnown,
        String decoration,
        String nameKey) {

    public ChartTarget {
        if (structureTag == null || structureTag.isBlank()) {
            throw new IllegalArgumentException("structureTag is required");
        }
        if (emeraldCost <= 0) {
            throw new IllegalArgumentException("emeraldCost must be positive, got " + emeraldCost);
        }
        if (tier == null) {
            throw new IllegalArgumentException("tier is required");
        }
        if (searchChunks <= 0) {
            throw new IllegalArgumentException("searchChunks must be positive, got " + searchChunks);
        }
        if (decoration == null || decoration.isBlank()) {
            throw new IllegalArgumentException("decoration is required");
        }
        if (nameKey == null || nameKey.isBlank()) {
            throw new IllegalArgumentException("nameKey is required");
        }
    }
}
