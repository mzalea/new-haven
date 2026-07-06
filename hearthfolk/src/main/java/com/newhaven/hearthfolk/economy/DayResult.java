package com.newhaven.hearthfolk.economy;

/**
 * The outcome of resolving one day of the ledger (spec §3.5): the new economic
 * state plus a full breakdown of the day's flows. The breakdown is what theater
 * fidelity performs when watched (§3.6) and what tests assert on — the numbers
 * are identical whether a player saw it happen or not.
 *
 * @param economy            resulting village state
 * @param produced           food units grown/caught today (season-scaled, capped)
 * @param consumed           food units villagers ate today
 * @param depositedToStock   net change to stand stock (negative = drawn down)
 * @param importedFood       food units bought via famine insurance
 * @param treasurySpent      emeralds spent on imports
 * @param trickleIn          emeralds added by the traveler trickle
 * @param unmetConsumption   food demand left unfilled — cosmetic only (thin
 *                           stock, no breeding), never starvation or decay
 */
public record DayResult(
        VillageEconomy economy,
        int produced,
        int consumed,
        int depositedToStock,
        int importedFood,
        int treasurySpent,
        int trickleIn,
        int unmetConsumption
) {}
