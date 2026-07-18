package com.newhaven.hearthfolk.role.ambient;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * One profession's ambient job-site beat (behaviors note §2, spec §5.7): the
 * generic "make every professioned villager visibly work" data row. A row is
 * pure theater — a particle, a positional sound on an interval, and an optional
 * held item the villager carries during its WORK bands. There is no economy in
 * this tier (roster ruling 2026-07-10): a librarian turning pages reads alive
 * from 20 blocks and banks nothing.
 *
 * <p>Registry-id strings (never {@code ResourceLocation}) so the row and its
 * validation stay Minecraft-free and unit-testable; {@link AmbientBeatRegistry}
 * resolves the strings against the live registries at tick time. Sitting is cut
 * from the MVP (ruling §3) so there is no seat/pose field — every beat is a
 * standing beat.
 *
 * @param profession       vanilla/modded profession id this row skins,
 *                         e.g. {@code "minecraft:librarian"}
 * @param particle         particle id emitted at the job-site face
 * @param sound            positional sound id played on {@code soundIntervalTicks}
 * @param soundIntervalTicks base ticks between sound plays (per-villager ±25%
 *                           jitter is applied at tick time so two smiths never
 *                           phase-lock)
 * @param heldItem         item id held for the whole WORK band, or empty
 * @param extra            reserved enum hook for beats that ever need more than
 *                         swing+particle+sound; unused at launch
 */
public record AmbientBeatRow(String profession,
                             String particle,
                             String sound,
                             int soundIntervalTicks,
                             Optional<String> heldItem,
                             Optional<String> extra) {

    /** {@code namespace:path} — lowercase, the vanilla resource-location shape. */
    private static final Pattern RESOURCE_ID =
            Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    /**
     * The floor every profession without its own row falls back to (behaviors
     * note §2): furnace-crackle smoke, no held item. Guaranteed in code so a
     * missing or empty datapack can never leave a villager inert — including
     * modded professions from structure mods that no row anticipated.
     */
    public static final AmbientBeatRow FALLBACK = new AmbientBeatRow(
            "hearthfolk:fallback",
            "minecraft:smoke",
            "minecraft:block.furnace.fire_crackle",
            140,
            Optional.empty(),
            Optional.empty());

    public AmbientBeatRow {
        requireId("profession", profession);
        requireId("particle", particle);
        requireId("sound", sound);
        if (soundIntervalTicks <= 0) {
            throw new IllegalArgumentException(
                    "sound_interval_ticks must be positive for " + profession);
        }
        heldItem.ifPresent(id -> requireId("held_item", id));
        extra.ifPresent(id -> {
            if (id.isBlank()) {
                throw new IllegalArgumentException("extra must be non-blank when present");
            }
        });
    }

    private static void requireId(String field, String value) {
        if (value == null || !RESOURCE_ID.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    field + " must be a namespace:path resource id, got " + value);
        }
    }
}
