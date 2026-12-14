package com.rarecandy.pokedraft.draft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ChemistryEngine {

    private ChemistryEngine() {
    }

    public static void recalculateRoster(DraftSession session, DraftBuildService buildService) {
        if (session == null) {
            return;
        }
        DraftedSlot[] roster = session.getRoster();
        for (int i = 0; i < roster.length; i++) {
            DraftedSlot slot = roster[i];
            if (slot == null) {
                continue;
            }

            Set<String> matchedTypes = new LinkedHashSet<>();
            boolean matchedGen = false;

            for (int j = 0; j < roster.length; j++) {
                if (i == j || roster[j] == null) {
                    continue;
                }
                DraftedSlot other = roster[j];
                for (String type : slot.getTypes()) {
                    if (other.getTypes().contains(type)) {
                        matchedTypes.add(type);
                    }
                }
                if (slot.getGeneration() > 0 && other.getGeneration() == slot.getGeneration()) {
                    matchedGen = true;
                }
            }

            List<String> synergies = buildSynergyLabels(matchedTypes, matchedGen, slot.getGeneration());
            int stacks = matchedTypes.size() + (matchedGen ? 1 : 0);
            DraftTier previousEffective = slot.getEffectiveTier();
            DraftTier newEffective = slot.getBaseTier().upgradeBy(stacks);

            slot.setChemistryStacks(stacks);
            slot.setActiveSynergies(synergies);
            slot.setEffectiveTier(newEffective);

            if (buildService != null && (newEffective != previousEffective || slot.getPokemon() == null)) {
                boolean keepShiny = slot.getPokemon() != null && slot.getPokemon().isShiny();
                slot.setPokemon(buildService.build(slot.getSpecies(), newEffective, slot.getCustomLoadout(), keepShiny));
            }
        }
    }

    public static ChemistryImpact simulatePick(DraftSession session, DraftOption candidate) {
        if (session == null || candidate == null) {
            return new ChemistryImpact(DraftTier.IRON, List.of(), Map.of());
        }

        DraftedSlot[] roster = session.getRoster();
        int skipSlot = session.isRerollActive() ? session.getActiveRerollTargetSlot() : -1;
        Set<String> candidateMatchedTypes = new LinkedHashSet<>();
        boolean candidateMatchedGen = false;

        for (int i = 0; i < roster.length; i++) {
            if (i == skipSlot) {
                continue;
            }
            DraftedSlot existing = roster[i];
            if (existing == null) {
                continue;
            }
            for (String type : candidate.getTypes()) {
                if (existing.getTypes().contains(type)) {
                    candidateMatchedTypes.add(type);
                }
            }
            if (candidate.getGeneration() > 0 && existing.getGeneration() == candidate.getGeneration()) {
                candidateMatchedGen = true;
            }
        }

        List<String> candidateSynergies = buildSynergyLabels(
                candidateMatchedTypes,
                candidateMatchedGen,
                candidate.getGeneration()
        );
        int candidateStacks = candidateMatchedTypes.size() + (candidateMatchedGen ? 1 : 0);
        DraftTier candidateEffectiveTier = candidate.getBaseTier().upgradeBy(candidateStacks);

        Map<Integer, DraftTier> teammateUpgrades = new LinkedHashMap<>();
        for (int j = 0; j < roster.length; j++) {
            if (j == skipSlot) {
                continue;
            }
            DraftedSlot existing = roster[j];
            if (existing == null) {
                continue;
            }

            Set<String> newMatchedTypes = new LinkedHashSet<>();
            boolean newMatchedGen = false;

            for (int k = 0; k < roster.length; k++) {
                if (k == j || k == skipSlot || roster[k] == null) {
                    continue;
                }
                DraftedSlot other = roster[k];
                for (String type : existing.getTypes()) {
                    if (other.getTypes().contains(type)) {
                        newMatchedTypes.add(type);
                    }
                }
                if (existing.getGeneration() > 0 && other.getGeneration() == existing.getGeneration()) {
                    newMatchedGen = true;
                }
            }

            for (String type : existing.getTypes()) {
                if (candidate.getTypes().contains(type)) {
                    newMatchedTypes.add(type);
                }
            }
            if (existing.getGeneration() > 0 && candidate.getGeneration() == existing.getGeneration()) {
                newMatchedGen = true;
            }

            int newStacks = newMatchedTypes.size() + (newMatchedGen ? 1 : 0);
            DraftTier simulatedTier = existing.getBaseTier().upgradeBy(newStacks);
            if (simulatedTier.getLevel() > existing.getEffectiveTier().getLevel()) {
                teammateUpgrades.put(j, simulatedTier);
            }
        }

        return new ChemistryImpact(candidateEffectiveTier, candidateSynergies, teammateUpgrades);
    }

    private static List<String> buildSynergyLabels(Set<String> matchedTypes, boolean matchedGen, int generation) {
        List<String> labels = new ArrayList<>();
        for (String type : matchedTypes) {
            labels.add("Type: " + formatLabel(type));
        }
        if (matchedGen && generation > 0) {
            labels.add("Gen " + generation);
        }
        return labels;
    }

    private static String formatLabel(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1).toLowerCase(Locale.ROOT);
    }
}
