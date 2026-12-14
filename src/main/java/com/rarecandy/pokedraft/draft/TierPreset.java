package com.rarecandy.pokedraft.draft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class TierPreset {
    private int minIv;
    private int perfectIvCount;
    private int totalEvs;
    private double hiddenAbilityChance;
    private double shinyChance;
    private boolean optimizeNature;
    private int minMovePower;
    private List<String> heldItemPool = new ArrayList<>();

    public TierPreset() {
    }

    public TierPreset(
            int minIv,
            int perfectIvCount,
            int totalEvs,
            double hiddenAbilityChance,
            double shinyChance,
            boolean optimizeNature,
            int minMovePower,
            List<String> heldItemPool
    ) {
        this.minIv = minIv;
        this.perfectIvCount = perfectIvCount;
        this.totalEvs = totalEvs;
        this.hiddenAbilityChance = hiddenAbilityChance;
        this.shinyChance = shinyChance;
        this.optimizeNature = optimizeNature;
        this.minMovePower = minMovePower;
        this.heldItemPool = heldItemPool != null ? new ArrayList<>(heldItemPool) : new ArrayList<>();
    }

    public int getMinIv() {
        return minIv;
    }

    public int getPerfectIvCount() {
        return perfectIvCount;
    }

    public int getTotalEvs() {
        return totalEvs;
    }

    public double getHiddenAbilityChance() {
        return hiddenAbilityChance;
    }

    public double getShinyChance() {
        return shinyChance;
    }

    public boolean isOptimizeNature() {
        return optimizeNature;
    }

    public int getMinMovePower() {
        return minMovePower;
    }

    public List<String> getHeldItemPool() {
        return heldItemPool;
    }

    public static Map<String, TierPreset> createDefaults() {
        Map<String, TierPreset> defaults = new LinkedHashMap<>();
        defaults.put(DraftTier.IRON.getKey(), new TierPreset(
                10, 1, 128, 0.10, 0.0, false, 45,
                List.of("pixelmon:oran_berry", "pixelmon:sitrus_berry")
        ));
        defaults.put(DraftTier.EMERALD.getKey(), new TierPreset(
                15, 2, 252, 0.25, 0.01, true, 60,
                List.of("pixelmon:sitrus_berry", "pixelmon:leftovers", "pixelmon:rocky_helmet")
        ));
        defaults.put(DraftTier.SAPPHIRE.getKey(), new TierPreset(
                20, 3, 380, 0.45, 0.02, true, 70,
                List.of("pixelmon:leftovers", "pixelmon:heavy_duty_boots", "pixelmon:expert_belt", "pixelmon:focus_sash")
        ));
        defaults.put(DraftTier.AMETHYST.getKey(), new TierPreset(
                26, 4, 508, 0.65, 0.05, true, 80,
                List.of("pixelmon:life_orb", "pixelmon:choice_band", "pixelmon:choice_specs", "pixelmon:choice_scarf", "pixelmon:assault_vest")
        ));
        defaults.put(DraftTier.APEX.getKey(), new TierPreset(
                31, 6, 510, 0.85, 0.10, true, 90,
                List.of("pixelmon:life_orb", "pixelmon:choice_band", "pixelmon:choice_specs", "pixelmon:choice_scarf", "pixelmon:leftovers", "pixelmon:focus_sash")
        ));
        return defaults;
    }
}
