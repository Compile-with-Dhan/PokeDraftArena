package com.rarecandy.pokedraft.draft;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.pokemon.species.Species;
import com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.LoadoutRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

public final class DraftPoolManager {

    private static final Random RANDOM = new Random();
    private static final List<Species> CAPTAIN_POOL = new ArrayList<>();
    private static final List<Species> STANDARD_POOL = new ArrayList<>();
    private static boolean initialized = false;

    private DraftPoolManager() {
    }

    public static void invalidateCache() {
        initialized = false;
        CAPTAIN_POOL.clear();
        STANDARD_POOL.clear();
    }

    public static void rebuildPools() {
        CAPTAIN_POOL.clear();
        STANDARD_POOL.clear();

        Set<String> blacklist = new HashSet<>();
        for (String entry : ConfigManager.speciesBlacklist) {
            if (entry != null) {
                blacklist.add(entry.trim().toLowerCase(Locale.ROOT));
            }
        }

        Set<String> whitelist = new HashSet<>();
        for (String entry : ConfigManager.captainWhitelist) {
            if (entry != null) {
                whitelist.add(entry.trim().toLowerCase(Locale.ROOT));
            }
        }

        for (Species species : PixelmonSpecies.getAll()) {
            if (!PixelmonCompat.isFullyEvolved(species)) {
                continue;
            }
            String lowerName = species.getName().toLowerCase(Locale.ROOT);
            if (blacklist.contains(lowerName)) {
                continue;
            }

            int bst = PixelmonCompat.getBaseStatTotal(species);
            if (bst >= ConfigManager.captainMinBst || whitelist.contains(lowerName)) {
                CAPTAIN_POOL.add(species);
            }
            if (bst >= ConfigManager.standardMinBst) {
                STANDARD_POOL.add(species);
            }
        }

        initialized = !CAPTAIN_POOL.isEmpty() || !STANDARD_POOL.isEmpty();
    }

    private static void ensureInitialized() {
        if (!initialized) {
            rebuildPools();
        }
    }

    public static List<Species> getCaptainPool() {
        ensureInitialized();
        return List.copyOf(CAPTAIN_POOL);
    }

    public static List<Species> getStandardPool() {
        ensureInitialized();
        return List.copyOf(STANDARD_POOL);
    }

    public record RolledSelection(
            String speciesName,
            DraftTier tier,
            LoadoutRepository.LoadoutEntry customLoadout,
            boolean customSource
    ) {
    }

    public static int getTotalCustomLoadoutCount() {
        return getTotalCustomLoadoutCount(LoadoutRepository.getDefault());
    }

    public static int getTotalCustomLoadoutCount(LoadoutRepository repository) {
        if (repository == null) {
            return 0;
        }
        int total = 0;
        for (DraftTier tier : DraftTier.values()) {
            total += repository.getEntries(tier).size();
        }
        return total;
    }

    public static List<DraftOption> rollPack(DraftSession session, boolean isCaptain, DraftBuildService buildService) {
        ensureInitialized();

        List<Species> sourcePool = isCaptain ? CAPTAIN_POOL : STANDARD_POOL;
        if (sourcePool.isEmpty()) {
            sourcePool = isCaptain ? STANDARD_POOL : CAPTAIN_POOL;
        }

        Set<String> excludedNames = new HashSet<>();
        if (session != null) {
            for (DraftedSlot slot : session.getRoster()) {
                if (slot != null && slot.getSpecies() != null) {
                    excludedNames.add(slot.getSpecies().getName().toLowerCase(Locale.ROOT));
                }
            }
        }

        Map<String, Species> defaultByLower = new HashMap<>();
        List<String> defaultSpeciesNames = new ArrayList<>(sourcePool.size());
        for (Species species : sourcePool) {
            if (species != null && species.getName() != null) {
                String lower = species.getName().toLowerCase(Locale.ROOT);
                if (!defaultByLower.containsKey(lower)) {
                    defaultByLower.put(lower, species);
                    defaultSpeciesNames.add(species.getName());
                }
            }
        }

        Map<String, Species> resolvedCache = new LinkedHashMap<>(defaultByLower);
        Predicate<String> speciesExists = name -> {
            if (name == null || name.isBlank()) {
                return false;
            }
            String lower = name.trim().toLowerCase(Locale.ROOT);
            if (resolvedCache.containsKey(lower)) {
                return resolvedCache.get(lower) != null;
            }
            Optional<Species> resolved = PixelmonCompat.resolveSpecies(name);
            resolvedCache.put(lower, resolved.orElse(null));
            return resolved.isPresent();
        };

        Map<String, Integer> bstCache = new HashMap<>();
        ToIntFunction<String> speciesBstLookup = name -> {
            if (name == null || name.isBlank()) {
                return -1;
            }
            String lower = name.trim().toLowerCase(Locale.ROOT);
            Integer cached = bstCache.get(lower);
            if (cached != null) {
                return cached;
            }
            Species sp = resolvedCache.get(lower);
            int bst = sp != null
                    ? PixelmonCompat.getBaseStatTotal(sp)
                    : PixelmonCompat.getSpeciesBaseStatTotal(name, null);
            bstCache.put(lower, bst);
            return bst;
        };

        Map<String, Double> weights = isCaptain ? ConfigManager.captainTierWeights : ConfigManager.standardTierWeights;
        List<RolledSelection> selections = selectPackCandidates(
                ConfigManager.draftPoolMode,
                isCaptain,
                excludedNames,
                LoadoutRepository.getDefault(),
                defaultSpeciesNames,
                weights,
                speciesExists,
                speciesBstLookup,
                ConfigManager.enforceTierBstRanges,
                RANDOM
        );

        List<DraftOption> options = new ArrayList<>(3);
        for (RolledSelection sel : selections) {
            String lower = sel.speciesName().toLowerCase(Locale.ROOT);
            Species chosen = resolvedCache.get(lower);
            if (chosen == null) {
                chosen = PixelmonCompat.resolveSpecies(sel.speciesName()).orElse(null);
            }
            if (chosen == null) {
                continue;
            }

            DraftTier baseTier = sel.tier() != null ? sel.tier() : DraftTier.IRON;
            TierPreset preset = ConfigManager.getTierPreset(baseTier);
            boolean shiny = preset != null && RANDOM.nextDouble() < preset.getShinyChance();
            LoadoutRepository.LoadoutEntry customLoadout = sel.customSource() ? sel.customLoadout() : null;
            Pokemon preview = buildService != null
                    ? buildService.build(chosen, baseTier, customLoadout, shiny)
                    : PixelmonCompat.buildCompetitivePokemon(chosen, baseTier, customLoadout, preset, shiny);

            List<String> types = PixelmonCompat.getTypeNames(chosen);
            int generation = PixelmonCompat.getGeneration(chosen);

            options.add(new DraftOption(chosen, chosen.getName(), baseTier, types, generation, preview, customLoadout));
        }

        return options;
    }

    public static List<RolledSelection> selectPackCandidates(
            String mode,
            boolean isCaptain,
            Set<String> excludedSpeciesLower,
            LoadoutRepository repository,
            List<String> defaultSpeciesNames,
            Map<String, Double> tierWeights,
            Predicate<String> speciesExistsFilter,
            Random rng
    ) {
        return selectPackCandidates(
                mode,
                isCaptain,
                excludedSpeciesLower,
                repository,
                defaultSpeciesNames,
                tierWeights,
                speciesExistsFilter,
                null,
                false,
                rng
        );
    }

    public static List<RolledSelection> selectPackCandidates(
            String mode,
            boolean isCaptain,
            Set<String> excludedSpeciesLower,
            LoadoutRepository repository,
            List<String> defaultSpeciesNames,
            Map<String, Double> tierWeights,
            Predicate<String> speciesExistsFilter,
            ToIntFunction<String> speciesBstLookup,
            boolean enforceBstRanges,
            Random rng
    ) {
        String resolvedMode = ConfigManager.normalizeDraftPoolMode(mode);
        Random random = rng != null ? rng : RANDOM;
        Set<String> excluded = new HashSet<>();
        if (excludedSpeciesLower != null) {
            for (String s : excludedSpeciesLower) {
                if (s != null && !s.isBlank()) {
                    excluded.add(s.trim().toLowerCase(Locale.ROOT));
                }
            }
        }

        List<String> allDefault = new ArrayList<>();
        if (defaultSpeciesNames != null) {
            for (String name : defaultSpeciesNames) {
                if (name != null && !name.isBlank()) {
                    allDefault.add(name.trim());
                }
            }
        }

        List<String> availableDefault = new ArrayList<>();
        for (String name : allDefault) {
            if (!excluded.contains(name.toLowerCase(Locale.ROOT))) {
                availableDefault.add(name);
            }
        }
        if (availableDefault.size() < 3) {
            availableDefault = new ArrayList<>(allDefault);
        }

        List<RolledSelection> results = new ArrayList<>(3);
        Set<String> packNames = new HashSet<>();
        boolean warnedCustomShortage = false;

        for (int i = 0; i < 3; i++) {
            DraftTier rolledTier = rollWeightedTier(tierWeights, random);

            if ("default_only".equals(resolvedMode)) {
                String pickedDefault = pickDefaultCandidate(
                        rolledTier,
                        availableDefault,
                        allDefault,
                        excluded,
                        packNames,
                        speciesBstLookup,
                        enforceBstRanges,
                        random
                );
                if (pickedDefault != null) {
                    packNames.add(pickedDefault.toLowerCase(Locale.ROOT));
                    results.add(new RolledSelection(pickedDefault, rolledTier, null, false));
                }
                continue;
            }

            if ("hybrid".equals(resolvedMode)) {
                RolledSelection customPick = pickCustomFromTier(
                        repository,
                        rolledTier,
                        isCaptain,
                        false,
                        packNames,
                        excluded,
                        speciesExistsFilter,
                        random
                );
                if (customPick != null) {
                    packNames.add(customPick.speciesName().toLowerCase(Locale.ROOT));
                    results.add(customPick);
                } else {
                    String pickedDefault = pickDefaultCandidate(
                            rolledTier,
                            availableDefault,
                            allDefault,
                            excluded,
                            packNames,
                            speciesBstLookup,
                            enforceBstRanges,
                            random
                    );
                    if (pickedDefault != null) {
                        packNames.add(pickedDefault.toLowerCase(Locale.ROOT));
                        results.add(new RolledSelection(pickedDefault, rolledTier, null, false));
                    }
                }
                continue;
            }

            RolledSelection customPick = pickCustomFromTier(
                    repository,
                    rolledTier,
                    isCaptain,
                    false,
                    packNames,
                    excluded,
                    speciesExistsFilter,
                    random
            );
            if (customPick == null) {
                customPick = pickCustomFromOtherTiers(
                        repository,
                        rolledTier,
                        isCaptain,
                        tierWeights,
                        packNames,
                        excluded,
                        speciesExistsFilter,
                        random
                );
            }
            if (customPick != null) {
                packNames.add(customPick.speciesName().toLowerCase(Locale.ROOT));
                results.add(customPick);
                continue;
            }

            if (!warnedCustomShortage) {
                System.err.println("[PokeDraft] WARNING: draftPoolMode is custom_only but total unique custom sets are insufficient; falling back for missing slots");
                warnedCustomShortage = true;
            }

            String pickedDefault = pickDefaultCandidate(
                    rolledTier,
                    availableDefault,
                    allDefault,
                    excluded,
                    packNames,
                    speciesBstLookup,
                    enforceBstRanges,
                    random
            );
            if (pickedDefault != null) {
                packNames.add(pickedDefault.toLowerCase(Locale.ROOT));
                results.add(new RolledSelection(pickedDefault, rolledTier, null, false));
            }
        }

        return results;
    }

    private static String pickDefaultCandidate(
            DraftTier rolledTier,
            List<String> availableDefault,
            List<String> allDefault,
            Set<String> excluded,
            Set<String> packNames,
            ToIntFunction<String> speciesBstLookup,
            boolean enforceBstRanges,
            Random random
    ) {
        if (enforceBstRanges && speciesBstLookup != null && rolledTier != null && !allDefault.isEmpty()) {
            int[] range = ConfigManager.getTierBstRange(rolledTier);
            int totalUnusedInBand = 0;
            List<String> unusedBandCandidates = new ArrayList<>();
            for (String name : allDefault) {
                String lower = name.toLowerCase(Locale.ROOT);
                if (excluded.contains(lower)) {
                    continue;
                }
                int bst = speciesBstLookup.applyAsInt(name);
                if (bst >= range[0] && bst <= range[1]) {
                    totalUnusedInBand++;
                    if (!packNames.contains(lower)) {
                        unusedBandCandidates.add(name);
                    }
                }
            }
            if (totalUnusedInBand >= 3 && !unusedBandCandidates.isEmpty()) {
                return unusedBandCandidates.get(random.nextInt(unusedBandCandidates.size()));
            }
        }
        return pickUniqueSpeciesName(availableDefault, packNames, allDefault, random);
    }

    private static RolledSelection pickCustomFromTier(
            LoadoutRepository repository,
            DraftTier tier,
            boolean isCaptain,
            boolean ignoreCaptainFilter,
            Set<String> packNames,
            Set<String> excluded,
            Predicate<String> speciesExistsFilter,
            Random random
    ) {
        if (repository == null || tier == null) {
            return null;
        }
        Map<String, LoadoutRepository.LoadoutEntry> entries = repository.getEntries(tier);
        if (entries.isEmpty()) {
            return null;
        }

        List<RolledSelection> captainMatched = new ArrayList<>();
        List<RolledSelection> generalMatched = new ArrayList<>();

        for (Map.Entry<String, LoadoutRepository.LoadoutEntry> mapEntry : entries.entrySet()) {
            LoadoutRepository.LoadoutEntry entry = mapEntry.getValue();
            if (entry == null || entry.species == null || entry.species.isBlank()) {
                continue;
            }
            String cleanSpecies = entry.species.trim();
            String lower = cleanSpecies.toLowerCase(Locale.ROOT);
            if (packNames.contains(lower) || excluded.contains(lower)) {
                continue;
            }
            if (speciesExistsFilter != null && !speciesExistsFilter.test(cleanSpecies)) {
                continue;
            }

            RolledSelection candidate = new RolledSelection(cleanSpecies, tier, entry.copy(), true);
            if (ignoreCaptainFilter) {
                generalMatched.add(candidate);
            } else if (isCaptain) {
                if (entry.captainOnly) {
                    captainMatched.add(candidate);
                }
                generalMatched.add(candidate);
            } else if (!entry.captainOnly) {
                generalMatched.add(candidate);
            }
        }

        List<RolledSelection> chosenPool = (isCaptain && !ignoreCaptainFilter && !captainMatched.isEmpty())
                ? captainMatched
                : generalMatched;
        if (chosenPool.isEmpty()) {
            return null;
        }
        return pickWeightedSelection(chosenPool, null, random);
    }

    private static RolledSelection pickCustomFromOtherTiers(
            LoadoutRepository repository,
            DraftTier excludedTier,
            boolean isCaptain,
            Map<String, Double> tierWeights,
            Set<String> packNames,
            Set<String> excluded,
            Predicate<String> speciesExistsFilter,
            Random random
    ) {
        if (repository == null) {
            return null;
        }
        List<RolledSelection> preferred = new ArrayList<>();
        List<RolledSelection> fallback = new ArrayList<>();

        for (DraftTier tier : DraftTier.values()) {
            if (tier == excludedTier) {
                continue;
            }
            for (LoadoutRepository.LoadoutEntry entry : repository.getEntries(tier).values()) {
                if (entry == null || entry.species == null || entry.species.isBlank()) {
                    continue;
                }
                String cleanSpecies = entry.species.trim();
                String lower = cleanSpecies.toLowerCase(Locale.ROOT);
                if (packNames.contains(lower) || excluded.contains(lower)) {
                    continue;
                }
                if (speciesExistsFilter != null && !speciesExistsFilter.test(cleanSpecies)) {
                    continue;
                }

                RolledSelection candidate = new RolledSelection(cleanSpecies, tier, entry.copy(), true);
                if (isCaptain) {
                    if (entry.captainOnly) {
                        preferred.add(candidate);
                    }
                    fallback.add(candidate);
                } else {
                    if (!entry.captainOnly) {
                        preferred.add(candidate);
                    }
                    fallback.add(candidate);
                }
            }
        }

        List<RolledSelection> target = !preferred.isEmpty() ? preferred : fallback;
        if (target.isEmpty()) {
            return null;
        }
        return pickWeightedSelection(target, tierWeights, random);
    }

    private static RolledSelection pickWeightedSelection(
            List<RolledSelection> candidates,
            Map<String, Double> tierWeights,
            Random random
    ) {
        if (candidates.size() == 1) {
            return candidates.get(0);
        }
        double totalWeight = 0.0;
        double[] weights = new double[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            RolledSelection candidate = candidates.get(i);
            double entryWeight = candidate.customLoadout() != null && candidate.customLoadout().weight > 0.0
                    ? candidate.customLoadout().weight
                    : 1.0;
            double tierMultiplier = 1.0;
            if (tierWeights != null && candidate.tier() != null) {
                tierMultiplier = Math.max(0.0, tierWeights.getOrDefault(candidate.tier().getKey(), 1.0));
            }
            double combined = entryWeight * (tierWeights != null && tierMultiplier > 0.0 ? tierMultiplier : 1.0);
            weights[i] = Math.max(0.0, combined);
            totalWeight += weights[i];
        }
        if (totalWeight <= 0.0) {
            return candidates.get(random.nextInt(candidates.size()));
        }
        double roll = random.nextDouble() * totalWeight;
        double cumulative = 0.0;
        for (int i = 0; i < candidates.size(); i++) {
            cumulative += weights[i];
            if (roll <= cumulative) {
                return candidates.get(i);
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    private static String pickUniqueSpeciesName(
            List<String> pool,
            Set<String> packNames,
            List<String> backupPool,
            Random random
    ) {
        List<String> filtered = new ArrayList<>();
        for (String name : pool) {
            if (!packNames.contains(name.toLowerCase(Locale.ROOT))) {
                filtered.add(name);
            }
        }
        if (filtered.isEmpty() && backupPool != null) {
            for (String name : backupPool) {
                if (!packNames.contains(name.toLowerCase(Locale.ROOT))) {
                    filtered.add(name);
                }
            }
        }
        List<String> target = !filtered.isEmpty() ? filtered : pool;
        if (target.isEmpty()) {
            return null;
        }
        return target.get(random.nextInt(target.size()));
    }

    private static DraftTier rollWeightedTier(Map<String, Double> weights, Random random) {
        double totalWeight = 0.0;
        for (DraftTier tier : DraftTier.values()) {
            double weight = weights != null ? Math.max(0.0, weights.getOrDefault(tier.getKey(), 0.0)) : 1.0;
            totalWeight += weight;
        }
        if (totalWeight <= 0.0) {
            return DraftTier.IRON;
        }

        double roll = random.nextDouble() * totalWeight;
        double cumulative = 0.0;
        for (DraftTier tier : DraftTier.values()) {
            double weight = weights != null ? Math.max(0.0, weights.getOrDefault(tier.getKey(), 0.0)) : 1.0;
            cumulative += weight;
            if (roll <= cumulative) {
                return tier;
            }
        }
        return DraftTier.IRON;
    }
}
