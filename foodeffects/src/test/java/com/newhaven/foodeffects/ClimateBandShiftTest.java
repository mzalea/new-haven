package com.newhaven.foodeffects;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Pure JUnit coverage for {@link ClimateBandShift} — no NeoForge runtime needed. */
class ClimateBandShiftTest {

    // --- winter: shift one step colder ---

    @Test
    void winterShiftsTropicalToWarm() {
        assertEquals("warm", ClimateBandShift.shift("tropical", Season.WINTER));
    }

    @Test
    void winterShiftsWarmToTemperate() {
        assertEquals("temperate", ClimateBandShift.shift("warm", Season.WINTER));
    }

    @Test
    void winterShiftsTemperateToOld() {
        assertEquals("cold", ClimateBandShift.shift("temperate", Season.WINTER));
    }

    @Test
    void winterShiftsColdToFrozen() {
        assertEquals("frozen", ClimateBandShift.shift("cold", Season.WINTER));
    }

    @Test
    void winterClampsAtFrozen() {
        assertEquals("frozen", ClimateBandShift.shift("frozen", Season.WINTER));
    }

    // --- spring: shift one step warmer ---

    @Test
    void springShiftsFrozenToCold() {
        assertEquals("cold", ClimateBandShift.shift("frozen", Season.SPRING));
    }

    @Test
    void springShiftsColdToTemperate() {
        assertEquals("temperate", ClimateBandShift.shift("cold", Season.SPRING));
    }

    @Test
    void springShiftsTemperateToWarm() {
        assertEquals("warm", ClimateBandShift.shift("temperate", Season.SPRING));
    }

    @Test
    void springShiftsWarmToTropical() {
        assertEquals("tropical", ClimateBandShift.shift("warm", Season.SPRING));
    }

    @Test
    void springClampsAtTropical() {
        assertEquals("tropical", ClimateBandShift.shift("tropical", Season.SPRING));
    }

    // --- summer and autumn: neutral ---

    @Test
    void summerLeavesTemperateUnchanged() {
        assertEquals("temperate", ClimateBandShift.shift("temperate", Season.SUMMER));
    }

    @Test
    void summerLeavesFrozenUnchanged() {
        assertEquals("frozen", ClimateBandShift.shift("frozen", Season.SUMMER));
    }

    @Test
    void autumnLeavesTropicalUnchanged() {
        assertEquals("tropical", ClimateBandShift.shift("tropical", Season.AUTUMN));
    }

    @Test
    void autumnLeavesColdUnchanged() {
        assertEquals("cold", ClimateBandShift.shift("cold", Season.AUTUMN));
    }

    // --- unknown band passthrough ---

    @Test
    void unknownBandPassesThroughInWinter() {
        assertEquals("abyss", ClimateBandShift.shift("abyss", Season.WINTER));
    }

    @Test
    void unknownBandPassesThroughInSpring() {
        assertEquals("cave_river", ClimateBandShift.shift("cave_river", Season.SPRING));
    }

    @Test
    void unknownBandPassesThroughInSummer() {
        assertEquals("magma", ClimateBandShift.shift("magma", Season.SUMMER));
    }
}
