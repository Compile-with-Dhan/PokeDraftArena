package com.rarecandy.pokedraft.draft;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.pokemon.species.Species;
import com.rarecandy.pokedraft.config.LoadoutRepository;

import java.util.ArrayList;
import java.util.List;

public class DraftedSlot {
    private final int slotIndex;
    private final boolean isCaptain;
    private final Species species;
    private final DraftTier baseTier;
    private DraftTier effectiveTier;
    private int chemistryStacks;
    private List<String> activeSynergies;
    private final List<String> types;
    private final int generation;
    private Pokemon pokemon;
    private final LoadoutRepository.LoadoutEntry customLoadout;

    public DraftedSlot(
            int slotIndex,
            boolean isCaptain,
            Species species,
            DraftTier baseTier,
            DraftTier effectiveTier,
            int chemistryStacks,
            List<String> activeSynergies,
            List<String> types,
            int generation,
            Pokemon pokemon
    ) {
        this(slotIndex, isCaptain, species, baseTier, effectiveTier, chemistryStacks, activeSynergies, types, generation, pokemon, null);
    }

    public DraftedSlot(
            int slotIndex,
            boolean isCaptain,
            Species species,
            DraftTier baseTier,
            DraftTier effectiveTier,
            int chemistryStacks,
            List<String> activeSynergies,
            List<String> types,
            int generation,
            Pokemon pokemon,
            LoadoutRepository.LoadoutEntry customLoadout
    ) {
        this.slotIndex = slotIndex;
        this.isCaptain = isCaptain;
        this.species = species;
        this.baseTier = baseTier;
        this.effectiveTier = effectiveTier;
        this.chemistryStacks = chemistryStacks;
        this.activeSynergies = activeSynergies != null ? new ArrayList<>(activeSynergies) : new ArrayList<>();
        this.types = types != null ? new ArrayList<>(types) : new ArrayList<>();
        this.generation = generation;
        this.pokemon = pokemon;
        this.customLoadout = customLoadout;
    }

    public int getSlotIndex() {
        return slotIndex;
    }

    public boolean isCaptain() {
        return isCaptain;
    }

    public Species getSpecies() {
        return species;
    }

    public DraftTier getBaseTier() {
        return baseTier;
    }

    public DraftTier getEffectiveTier() {
        return effectiveTier;
    }

    public void setEffectiveTier(DraftTier effectiveTier) {
        this.effectiveTier = effectiveTier;
    }

    public int getChemistryStacks() {
        return chemistryStacks;
    }

    public void setChemistryStacks(int chemistryStacks) {
        this.chemistryStacks = chemistryStacks;
    }

    public List<String> getActiveSynergies() {
        return activeSynergies;
    }

    public void setActiveSynergies(List<String> activeSynergies) {
        this.activeSynergies = activeSynergies != null ? new ArrayList<>(activeSynergies) : new ArrayList<>();
    }

    public List<String> getTypes() {
        return types;
    }

    public int getGeneration() {
        return generation;
    }

    public Pokemon getPokemon() {
        return pokemon;
    }

    public void setPokemon(Pokemon pokemon) {
        this.pokemon = pokemon;
    }

    public LoadoutRepository.LoadoutEntry getCustomLoadout() {
        return customLoadout;
    }
}
