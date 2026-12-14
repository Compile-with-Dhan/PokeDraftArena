package com.rarecandy.pokedraft.draft;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.pokemon.species.Species;
import com.rarecandy.pokedraft.config.LoadoutRepository;

import java.util.List;

public class DraftOption {
    private final Species species;
    private final String speciesName;
    private final DraftTier baseTier;
    private final List<String> types;
    private final int generation;
    private final Pokemon previewPokemon;
    private final LoadoutRepository.LoadoutEntry customLoadout;

    public DraftOption(
            Species species,
            String speciesName,
            DraftTier baseTier,
            List<String> types,
            int generation,
            Pokemon previewPokemon
    ) {
        this(species, speciesName, baseTier, types, generation, previewPokemon, null);
    }

    public DraftOption(
            Species species,
            String speciesName,
            DraftTier baseTier,
            List<String> types,
            int generation,
            Pokemon previewPokemon,
            LoadoutRepository.LoadoutEntry customLoadout
    ) {
        this.species = species;
        this.speciesName = speciesName;
        this.baseTier = baseTier;
        this.types = types;
        this.generation = generation;
        this.previewPokemon = previewPokemon;
        this.customLoadout = customLoadout;
    }

    public Species getSpecies() {
        return species;
    }

    public String getSpeciesName() {
        return speciesName;
    }

    public DraftTier getBaseTier() {
        return baseTier;
    }

    public List<String> getTypes() {
        return types;
    }

    public int getGeneration() {
        return generation;
    }

    public Pokemon getPreviewPokemon() {
        return previewPokemon;
    }

    public LoadoutRepository.LoadoutEntry getCustomLoadout() {
        return customLoadout;
    }
}
