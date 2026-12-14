package com.rarecandy.pokedraft.draft;

import java.util.Locale;

public enum DraftTier {
    IRON(0, "#B0B7C0"),
    EMERALD(1, "#2ECC71"),
    SAPPHIRE(2, "#3498DB"),
    AMETHYST(3, "#9B59B6"),
    APEX(4, "#F1C40F");

    private final int level;
    private final String hexColor;

    DraftTier(int level, String hexColor) {
        this.level = level;
        this.hexColor = hexColor;
    }

    public int getLevel() {
        return level;
    }

    public String getHexColor() {
        return hexColor;
    }

    public String getKey() {
        return name().toLowerCase(Locale.ROOT);
    }

    public DraftTier upgradeBy(int steps) {
        if (steps <= 0) {
            return this;
        }
        DraftTier[] values = values();
        int targetIndex = Math.min(values.length - 1, this.level + steps);
        return values[targetIndex];
    }

    public static DraftTier fromString(String value) {
        if (value == null || value.isEmpty()) {
            return IRON;
        }
        for (DraftTier tier : values()) {
            if (tier.name().equalsIgnoreCase(value.trim())) {
                return tier;
            }
        }
        return IRON;
    }
}
