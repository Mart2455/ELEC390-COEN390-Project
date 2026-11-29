package com.example.coen390.fridgefriends.model;

/** Health Canada refrigeration guidance for specific categories stored at 4 °C or below. */
public enum StorageEstimate {
    RAW_GROUND_MEAT("Raw ground meat", 1, 2),
    WHOLE_RAW_POULTRY("Whole raw chicken or turkey", 2, 3),
    HARD_COOKED_EGGS("Hard-cooked eggs", 7, 7);

    private final String category;
    private final int minDays;
    private final int maxDays;

    StorageEstimate(String category, int minDays, int maxDays) {
        this.category = category;
        this.minDays = minDays;
        this.maxDays = maxDays;
    }

    public String getCategory() {
        return category;
    }

    public int getMinDays() {
        return minDays;
    }

    public int getMaxDays() {
        return maxDays;
    }

    public static StorageEstimate forCategory(String category) {
        if (category == null) {
            return null;
        }
        String name = category.trim();
        for (StorageEstimate estimate : values()) {
            if (estimate.category.equalsIgnoreCase(name)) {
                return estimate;
            }
        }
        return null;
    }
}
