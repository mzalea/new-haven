package com.newhaven.hearthfolk.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class VillageEconomyTest {

    @Test
    void normalTrade() {
        VillageEconomy before = new VillageEconomy(10, 20, 5L);
        VillageEconomy after = before.withTrade(3, 4);
        assertEquals(14, after.treasury());
        assertEquals(17, after.foodStock());
        assertEquals(5L, after.lastSimulatedDay());
    }

    @Test
    void overSellClampsToZero() {
        VillageEconomy before = new VillageEconomy(0, 5, 0L);
        VillageEconomy after = before.withTrade(10, 1);
        assertEquals(0, after.foodStock());
    }

    @Test
    void negativePayIsIgnored() {
        VillageEconomy before = new VillageEconomy(10, 5, 0L);
        VillageEconomy after = before.withTrade(1, -99);
        assertEquals(10, after.treasury());
    }

    @Test
    void zeroTradeIsIdentity() {
        VillageEconomy before = new VillageEconomy(7, 13, 3L);
        VillageEconomy after = before.withTrade(0, 0);
        assertEquals(before.treasury(), after.treasury());
        assertEquals(before.foodStock(), after.foodStock());
        assertEquals(before.lastSimulatedDay(), after.lastSimulatedDay());
    }

    @Test
    void negativeFoodSoldIsIgnored() {
        VillageEconomy before = new VillageEconomy(0, 10, 0L);
        VillageEconomy after = before.withTrade(-5, 0);
        assertEquals(10, after.foodStock());
    }
}
