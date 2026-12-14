package com.rarecandy.pokedraft.draft;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.pokemon.species.Species;
import com.rarecandy.pokedraft.config.LoadoutRepository;

@FunctionalInterface
public interface DraftBuildService {
    Pokemon build(Species species, DraftTier tier, boolean shiny);

    default Pokemon build(Species species, DraftTier tier, LoadoutRepository.LoadoutEntry customLoadout, boolean shiny) {
        return build(species, tier, shiny);
    }
}
