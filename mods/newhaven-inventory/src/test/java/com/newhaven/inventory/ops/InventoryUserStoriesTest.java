package com.newhaven.inventory.ops;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class InventoryUserStoriesTest {
    @Test
    void storySortAChestCompactsAndGroupsUsefulThingsOnlyInTheChest() {
        List<StorySlot> slots = List.of(
                box("minecraft:cod", 12),
                box("minecraft:apple", 3),
                box("minecraft:cod", 60),
                main("minecraft:kelp", 9),
                hotbar("minecraft:spyglass", 1));

        StoryInventoryOps.apply(slots, InventoryAction.SORT_CONTAINER);

        assertSlot(slots.get(0), "minecraft:cod", 64);
        assertSlot(slots.get(1), "minecraft:cod", 8);
        assertSlot(slots.get(2), "minecraft:apple", 3);
        assertSlot(slots.get(3), "minecraft:kelp", 9);
        assertSlot(slots.get(4), "minecraft:spyglass", 1);
    }

    @Test
    void storySupremeSortingGroupsTheStuffPlayersReachForTogether() {
        List<StorySlot> slots = List.of(
                box("minecraft:oak_fence", 4),
                box("minecraft:wheat_seeds", 12),
                box("minecraft:stone_pickaxe", 1),
                box("minecraft:oak_planks", 16),
                box("minecraft:iron_ingot", 8),
                box("minecraft:wheat", 6));

        StoryInventoryOps.apply(slots, InventoryAction.SORT_CONTAINER);

        assertSlot(slots.get(0), "minecraft:wheat", 6);
        assertSlot(slots.get(1), "minecraft:wheat_seeds", 12);
        assertSlot(slots.get(2), "minecraft:iron_ingot", 8);
        assertSlot(slots.get(3), "minecraft:oak_fence", 4);
        assertSlot(slots.get(4), "minecraft:oak_planks", 16);
        assertSlot(slots.get(5), "minecraft:stone_pickaxe", 1);
    }

    @Test
    void storySortingKeepsTinyCategoryRunsCompact() {
        List<StorySlot> slots = boxSlots(12,
                box("minecraft:wheat", 6),
                box("minecraft:cod", 4),
                box("minecraft:oak_planks", 16));

        StoryInventoryOps.apply(slots, InventoryAction.SORT_CONTAINER);

        assertSlot(slots.get(0), "minecraft:cod", 4);
        assertSlot(slots.get(1), "minecraft:wheat", 6);
        assertSlot(slots.get(2), "minecraft:oak_planks", 16);
        assertEmpty(slots.get(3));
    }

    @Test
    void storyDoubleChestUsesRowsAsShelvesForRealGroupsWithoutWastingEveryTinyCategory() {
        List<StorySlot> slots = boxSlots(54,
                box("minecraft:oak_log", 32),
                box("minecraft:cod", 12),
                box("aquaculture:tuna", 6),
                box("minecraft:wheat", 8),
                box("minecraft:salmon", 4),
                box("minecraft:carrot", 10),
                box("minecraft:potato", 14),
                box("minecraft:beetroot", 9),
                box("minecraft:leather", 3),
                box("minecraft:string", 5),
                box("minecraft:coal", 12),
                box("minecraft:iron_ingot", 7),
                box("minecraft:copper_ingot", 11),
                box("minecraft:oak_planks", 24),
                box("minecraft:stone", 40),
                box("minecraft:fishing_rod", 1),
                box("minecraft:bucket", 1));

        StoryInventoryOps.apply(slots, InventoryAction.SORT_CONTAINER);

        assertSlot(slots.get(0), "minecraft:cod", 12);
        assertSlot(slots.get(1), "minecraft:salmon", 4);
        assertSlot(slots.get(2), "aquaculture:tuna", 6);
        assertSlot(slots.get(3), "minecraft:beetroot", 9);
        assertSlot(slots.get(6), "minecraft:wheat", 8);
        assertEmpty(slots.get(7));
        assertEmpty(slots.get(8));
        assertSlot(slots.get(9), "minecraft:leather", 3);
        assertSlot(slots.get(10), "minecraft:string", 5);
        assertSlot(slots.get(11), "minecraft:coal", 12);
        assertSlot(slots.get(13), "minecraft:iron_ingot", 7);
        assertSlot(slots.get(14), "minecraft:oak_log", 32);
        assertSlot(slots.get(15), "minecraft:oak_planks", 24);
        assertSlot(slots.get(16), "minecraft:stone", 40);
        assertSlot(slots.get(17), "minecraft:fishing_rod", 1);
        assertSlot(slots.get(18), "minecraft:bucket", 1);
    }

    @Test
    void storyLargeChestDoesNotLeaveHalfTheFirstRowEmptyAfterSorting() {
        List<StorySlot> slots = boxSlots(54,
                box("minecraft:copper_ingot", 7),
                box("minecraft:wheat", 3),
                box("minecraft:bread", 2),
                box("minecraft:carrot", 2),
                box("minecraft:leather", 1),
                box("minecraft:string", 7),
                box("minecraft:coal", 19),
                box("minecraft:iron_ingot", 7),
                box("minecraft:lapis_lazuli", 13),
                box("minecraft:paper", 11),
                box("minecraft:redstone", 6),
                box("minecraft:oak_planks", 6),
                box("minecraft:dirt", 32),
                box("minecraft:cobblestone", 64),
                box("minecraft:gravel", 64),
                box("minecraft:sand", 16),
                box("minecraft:bucket", 1),
                box("minecraft:torch", 26),
                box("minecraft:potion", 1),
                box("minecraft:rotten_flesh", 22),
                box("minecraft:cooked_cod", 1));

        StoryInventoryOps.apply(slots, InventoryAction.SORT_CONTAINER);

        for (int i = 0; i < 7; i++) {
            assertOccupied(slots.get(i));
        }
        assertSlot(slots.get(0), "minecraft:cooked_cod", 1);
        assertSlot(slots.get(1), "minecraft:bread", 2);
        assertSlot(slots.get(2), "minecraft:carrot", 2);
        assertSlot(slots.get(3), "minecraft:wheat", 3);
        assertSlot(slots.get(4), "minecraft:leather", 1);
    }

    @Test
    void storySingleChestGivesBigFoodAndCropGroupsBreathingRoomButStillUsesTheBox() {
        List<StorySlot> slots = boxSlots(27,
                box("minecraft:cod", 12),
                box("minecraft:salmon", 4),
                box("aquaculture:atlantic_cod", 8),
                box("aquaculture:tuna", 6),
                box("minecraft:wheat", 8),
                box("minecraft:carrot", 10),
                box("minecraft:potato", 14),
                box("minecraft:beetroot", 9),
                box("minecraft:oak_log", 32),
                box("minecraft:stone", 40));

        StoryInventoryOps.apply(slots, InventoryAction.SORT_CONTAINER);

        assertSlot(slots.get(0), "aquaculture:atlantic_cod", 8);
        assertSlot(slots.get(1), "minecraft:cod", 12);
        assertSlot(slots.get(2), "minecraft:salmon", 4);
        assertSlot(slots.get(3), "aquaculture:tuna", 6);
        assertSlot(slots.get(4), "minecraft:beetroot", 9);
        assertSlot(slots.get(7), "minecraft:wheat", 8);
        assertEmpty(slots.get(8));
        assertSlot(slots.get(9), "minecraft:oak_log", 32);
        assertSlot(slots.get(10), "minecraft:stone", 40);
    }

    @Test
    void storyPlayerInventorySortKeepsAdventureGearFirstAndHotbarUntouched() {
        List<StorySlot> slots = mainSlots(27,
                main("minecraft:wheat", 8),
                main("minecraft:stone_pickaxe", 1),
                main("minecraft:cod", 12),
                main("minecraft:torch", 32),
                main("minecraft:iron_axe", 1),
                main("minecraft:bucket", 1),
                main("minecraft:oak_log", 20),
                main("minecraft:iron_ingot", 7));
        slots.add(hotbar("minecraft:fishing_rod", 1));

        StoryInventoryOps.apply(slots, InventoryAction.SORT_PLAYER);

        assertSlot(slots.get(0), "minecraft:iron_axe", 1);
        assertSlot(slots.get(1), "minecraft:stone_pickaxe", 1);
        assertSlot(slots.get(2), "minecraft:bucket", 1);
        assertSlot(slots.get(3), "minecraft:torch", 32);
        assertSlot(slots.get(4), "minecraft:cod", 12);
        assertSlot(slots.get(5), "minecraft:wheat", 8);
        assertSlot(slots.get(6), "minecraft:iron_ingot", 7);
        assertSlot(slots.get(7), "minecraft:oak_log", 20);
        assertSlot(slots.get(27), "minecraft:fishing_rod", 1);
    }

    @Test
    void storyBackpackStaysCompactUnlessThereIsARealShelfWorthOfStuff() {
        List<StorySlot> slots = boxSlots(18,
                box("minecraft:cod", 12),
                box("aquaculture:atlantic_cod", 8),
                box("aquaculture:tuna", 6),
                box("minecraft:salmon", 4),
                box("minecraft:wheat", 8),
                box("minecraft:carrot", 10),
                box("minecraft:oak_log", 32));

        StoryInventoryOps.apply(slots, InventoryAction.SORT_CONTAINER);

        assertSlot(slots.get(0), "aquaculture:atlantic_cod", 8);
        assertSlot(slots.get(1), "minecraft:cod", 12);
        assertSlot(slots.get(2), "minecraft:salmon", 4);
        assertSlot(slots.get(3), "aquaculture:tuna", 6);
        assertSlot(slots.get(4), "minecraft:carrot", 10);
        assertSlot(slots.get(5), "minecraft:wheat", 8);
        assertSlot(slots.get(6), "minecraft:oak_log", 32);
    }

    @Test
    void storySortMyBagLeavesTheHotbarExactlyAsISetIt() {
        List<StorySlot> slots = List.of(
                main("minecraft:wheat", 10),
                main("minecraft:beetroot", 4),
                main("minecraft:wheat", 60),
                hotbar("minecraft:iron_axe", 1));

        StoryInventoryOps.apply(slots, InventoryAction.SORT_PLAYER);

        assertSlot(slots.get(0), "minecraft:beetroot", 4);
        assertSlot(slots.get(1), "minecraft:wheat", 64);
        assertSlot(slots.get(2), "minecraft:wheat", 6);
        assertSlot(slots.get(3), "minecraft:iron_axe", 1);
    }

    @Test
    void storyPutAwayClearsMyMainBagIntoAChestButLeavesToolsOnMyHotbar() {
        List<StorySlot> slots = List.of(
                box("minecraft:cod", 60),
                emptyBox(),
                main("minecraft:cod", 7),
                main("minecraft:kelp", 5),
                hotbar("minecraft:stone_pickaxe", 1));

        StoryInventoryOps.apply(slots, InventoryAction.PUT_AWAY);

        assertSlot(slots.get(0), "minecraft:cod", 64);
        assertSlot(slots.get(1), "minecraft:cod", 3);
        assertEmpty(slots.get(2));
        assertSlot(slots.get(3), "minecraft:kelp", 5);
        assertSlot(slots.get(4), "minecraft:stone_pickaxe", 1);
    }

    @Test
    void storyMatchInOnlyMovesThingsTheContainerAlreadyHolds() {
        List<StorySlot> slots = List.of(
                box("minecraft:cod", 3),
                emptyBox(),
                main("minecraft:cod", 5),
                main("minecraft:kelp", 6),
                hotbar("minecraft:map", 1));

        StoryInventoryOps.apply(slots, InventoryAction.MATCH_IN);

        assertSlot(slots.get(0), "minecraft:cod", 8);
        assertEmpty(slots.get(1));
        assertEmpty(slots.get(2));
        assertSlot(slots.get(3), "minecraft:kelp", 6);
        assertSlot(slots.get(4), "minecraft:map", 1);
    }

    @Test
    void storyTakeOutMovesAChestIntoMyMainBagButNeverIntoMyHotbar() {
        List<StorySlot> slots = List.of(
                box("minecraft:apple", 10),
                box("minecraft:cod", 4),
                main("minecraft:apple", 60),
                emptyMain(),
                emptyMain(),
                hotbar("minecraft:bucket", 1));

        StoryInventoryOps.apply(slots, InventoryAction.TAKE_OUT);

        assertEmpty(slots.get(0));
        assertEmpty(slots.get(1));
        assertSlot(slots.get(2), "minecraft:apple", 64);
        assertSlot(slots.get(3), "minecraft:apple", 6);
        assertSlot(slots.get(4), "minecraft:cod", 4);
        assertSlot(slots.get(5), "minecraft:bucket", 1);
    }

    @Test
    void storyCozyBackpackBehavesLikeAnySmallContainer() {
        List<StorySlot> slots = List.of(
                box("aquaculture:atlantic_cod", 8),
                emptyBox(),
                main("aquaculture:atlantic_cod", 9),
                main("minecraft:bread", 2),
                hotbar("minecraft:fishing_rod", 1));

        StoryInventoryOps.apply(slots, InventoryAction.MATCH_IN);

        assertSlot(slots.get(0), "aquaculture:atlantic_cod", 17);
        assertEmpty(slots.get(1));
        assertEmpty(slots.get(2));
        assertSlot(slots.get(3), "minecraft:bread", 2);
        assertSlot(slots.get(4), "minecraft:fishing_rod", 1);
    }

    @Test
    void storySmallShipHoldCanBeEmptiedIntoMyBagForDockUnloading() {
        List<StorySlot> slots = List.of(
                box("minecraft:oak_log", 32),
                box("minecraft:coal", 16),
                emptyMain(),
                emptyMain(),
                hotbar("minecraft:compass", 1));

        StoryInventoryOps.apply(slots, InventoryAction.TAKE_OUT);

        assertEmpty(slots.get(0));
        assertEmpty(slots.get(1));
        assertSlot(slots.get(2), "minecraft:oak_log", 32);
        assertSlot(slots.get(3), "minecraft:coal", 16);
        assertSlot(slots.get(4), "minecraft:compass", 1);
    }

    @Test
    void storyShelfWithFilteredSlotsKeepsItemsOutOfSlotsThatRejectThem() {
        List<StorySlot> slots = List.of(
                new StorySlot(SlotGroup.CONTAINER, StoryStack.of("minecraft:cod", 4), 64,
                        stack -> stack.key().contains("bottle")),
                emptyBox(),
                main("minecraft:cod", 4),
                main("minecraft:glass_bottle", 3));

        StoryInventoryOps.apply(slots, InventoryAction.PUT_AWAY);

        assertSlot(slots.get(0), "minecraft:cod", 4);
        assertSlot(slots.get(1), "minecraft:cod", 4);
        assertEmpty(slots.get(2));
        assertSlot(slots.get(3), "minecraft:glass_bottle", 3);
    }

    @Test
    void storySortingTinyCrateSlotsNeverOverfillsThem() {
        List<StorySlot> slots = List.of(
                new StorySlot(SlotGroup.CONTAINER, StoryStack.of("minecraft:cod", 12), 16, stack -> true),
                new StorySlot(SlotGroup.CONTAINER, StoryStack.of("minecraft:cod", 12), 16, stack -> true),
                new StorySlot(SlotGroup.CONTAINER, StoryStack.of("minecraft:cod", 12), 16, stack -> true));

        StoryInventoryOps.apply(slots, InventoryAction.SORT_CONTAINER);

        assertSlot(slots.get(0), "minecraft:cod", 16);
        assertSlot(slots.get(1), "minecraft:cod", 16);
        assertSlot(slots.get(2), "minecraft:cod", 4);
    }

    @Test
    void storyTakingOutStopsPolitelyWhenMyBagIsFull() {
        List<StorySlot> slots = List.of(
                box("minecraft:cod", 20),
                main("minecraft:cod", 60),
                hotbar("minecraft:fishing_rod", 1));

        StoryInventoryOps.apply(slots, InventoryAction.TAKE_OUT);

        assertSlot(slots.get(0), "minecraft:cod", 16);
        assertSlot(slots.get(1), "minecraft:cod", 64);
        assertSlot(slots.get(2), "minecraft:fishing_rod", 1);
    }

    private static StorySlot box(String key, int count) {
        return new StorySlot(SlotGroup.CONTAINER, StoryStack.of(key, count));
    }

    private static StorySlot emptyBox() {
        return new StorySlot(SlotGroup.CONTAINER, StoryStack.EMPTY);
    }

    private static List<StorySlot> boxSlots(int size, StorySlot... occupied) {
        List<StorySlot> slots = new ArrayList<>(List.of(occupied));
        while (slots.size() < size) {
            slots.add(emptyBox());
        }
        return slots;
    }

    private static StorySlot main(String key, int count) {
        return new StorySlot(SlotGroup.PLAYER_MAIN, StoryStack.of(key, count));
    }

    private static StorySlot emptyMain() {
        return new StorySlot(SlotGroup.PLAYER_MAIN, StoryStack.EMPTY);
    }

    private static List<StorySlot> mainSlots(int size, StorySlot... occupied) {
        List<StorySlot> slots = new ArrayList<>(List.of(occupied));
        while (slots.size() < size) {
            slots.add(emptyMain());
        }
        return slots;
    }

    private static StorySlot hotbar(String key, int count) {
        return new StorySlot(SlotGroup.HOTBAR, StoryStack.of(key, count));
    }

    private static void assertSlot(StorySlot slot, String key, int count) {
        assertEquals(key, slot.stack().key());
        assertEquals(count, slot.stack().count());
    }

    private static void assertEmpty(StorySlot slot) {
        assertEquals(true, slot.stack().isEmpty());
    }

    private static void assertOccupied(StorySlot slot) {
        assertEquals(false, slot.stack().isEmpty());
    }
}
