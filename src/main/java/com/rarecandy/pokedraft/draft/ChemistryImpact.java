package com.rarecandy.pokedraft.draft;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ChemistryImpact {
    private final DraftTier candidateEffectiveTier;
    private final List<String> candidateSynergies;
    private final Map<Integer, DraftTier> teammateUpgrades;

    public ChemistryImpact(
            DraftTier candidateEffectiveTier,
            List<String> candidateSynergies,
            Map<Integer, DraftTier> teammateUpgrades
    ) {
        this.candidateEffectiveTier = candidateEffectiveTier;
        this.candidateSynergies = candidateSynergies != null ? List.copyOf(candidateSynergies) : List.of();
        this.teammateUpgrades = teammateUpgrades != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(teammateUpgrades))
                : Map.of();
    }

    public DraftTier getCandidateEffectiveTier() {
        return candidateEffectiveTier;
    }

    public List<String> getCandidateSynergies() {
        return candidateSynergies;
    }

    public Map<Integer, DraftTier> getTeammateUpgrades() {
        return teammateUpgrades;
    }
}
