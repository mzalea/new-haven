package com.newhaven.inventory.ops;

final class InventorySortKey {
    private InventorySortKey() {}

    static String of(String itemId) {
        return of(SlotGroup.CONTAINER, itemId);
    }

    static String of(SlotGroup group, String itemId) {
        String path = path(itemId);
        return String.format("%02d|%s|%s", categoryOf(group, itemId), family(path), itemId);
    }

    static int categoryOf(String itemId) {
        return categoryOf(SlotGroup.CONTAINER, itemId);
    }

    static int categoryOf(SlotGroup group, String itemId) {
        return category(group, path(itemId));
    }

    private static String path(String itemId) {
        int split = itemId.indexOf(':');
        return split >= 0 ? itemId.substring(split + 1) : itemId;
    }

    private static int category(SlotGroup group, String path) {
        int family = itemFamily(path);
        if (group == SlotGroup.PLAYER_MAIN) {
            return switch (family) {
                case 0 -> 0;
                case 7 -> 1;
                case 1, 2 -> 2;
                case 4 -> 3;
                case 5, 6 -> 4;
                case 3 -> 5;
                default -> 6;
            };
        }
        return switch (family) {
            case 1 -> 0;
            case 2 -> 1;
            case 3 -> 2;
            case 4 -> 3;
            case 5 -> 4;
            case 6 -> 5;
            case 0 -> 6;
            case 7 -> 7;
            default -> 8;
        };
    }

    private static int itemFamily(String path) {
        if (endsWithAny(path, "sword", "pickaxe", "axe", "shovel", "hoe", "helmet", "chestplate", "leggings", "boots")
                || containsAny(path, "fishing_rod", "bow", "trident", "shield", "shears", "brush")) {
            return 0;
        }
        if (containsAny(path, "kelp", "cod", "salmon", "fish", "tuna", "clam", "crab", "lobster", "shrimp", "squid")) {
            return 1;
        }
        if (containsAny(path, "seed", "wheat", "carrot", "potato", "beetroot", "tomato", "cabbage", "onion", "rice",
                "berry", "berries", "apple", "bread", "soup", "stew", "pie", "cake", "cookie")) {
            return 2;
        }
        if (containsAny(path, "leather", "feather", "wool", "string", "bone", "egg", "shell", "scale", "meat", "hide")) {
            return 3;
        }
        if (containsAny(path, "ingot", "nugget", "gem", "diamond", "emerald", "coal", "iron", "gold", "copper", "redstone",
                "lapis", "quartz", "clay", "brick", "flint", "stick", "paper", "dust", "resin")) {
            return 4;
        }
        if (containsAny(path, "log", "wood", "plank", "slab", "stairs", "fence", "door", "trapdoor", "sapling", "leaves")) {
            return 5;
        }
        if (containsAny(path, "stone", "dirt", "sand", "gravel", "glass", "terracotta", "block", "wall", "moss", "carpet")) {
            return 6;
        }
        if (containsAny(path, "bucket", "bottle", "bowl", "map", "book", "torch", "lantern", "bed", "boat", "minecart",
                "compass", "clock", "lead", "name_tag")) {
            return 7;
        }
        return 8;
    }

    private static String family(String path) {
        String wood = firstMatch(path, "oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry",
                "bamboo", "crimson", "warped", "palm", "walnut", "pine", "willow", "redwood", "maple", "aspen");
        if (!wood.isEmpty()) {
            return wood;
        }
        return path.replaceFirst("^raw_", "")
                .replaceFirst("^cooked_", "")
                .replaceFirst("^wild_", "")
                .replaceFirst("_seeds$", "")
                .replaceFirst("_seed$", "")
                .replaceFirst("_crop$", "")
                .replaceFirst("_block$", "");
    }

    private static boolean endsWithAny(String value, String... suffixes) {
        for (String suffix : suffixes) {
            if (value.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAny(String value, String... needles) {
        for (String needle : needles) {
            if (value.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static String firstMatch(String value, String... needles) {
        for (String needle : needles) {
            if (value.contains(needle)) {
                return needle;
            }
        }
        return "";
    }
}
