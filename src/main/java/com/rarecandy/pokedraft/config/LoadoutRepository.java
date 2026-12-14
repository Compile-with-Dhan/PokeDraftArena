package com.rarecandy.pokedraft.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.logging.LogUtils;
import com.rarecandy.pokedraft.draft.DraftPoolManager;
import com.rarecandy.pokedraft.draft.DraftTier;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class LoadoutRepository {

    public static class LoadoutEntry extends ConfigManager.PokemonLoadout {

        public LoadoutEntry() {
        }

        public LoadoutEntry(LoadoutEntry other) {
            if (other != null) {
                this.species = other.species;
                this.form = other.form;
                this.ability = other.ability;
                this.nature = other.nature;
                this.heldItem = other.heldItem;
                this.moves = other.moves != null ? new ArrayList<>(other.moves) : new ArrayList<>();
                this.ivs = other.ivs != null ? new LinkedHashMap<>(other.ivs) : new LinkedHashMap<>();
                this.evs = other.evs != null ? new LinkedHashMap<>(other.evs) : new LinkedHashMap<>();
                this.shiny = other.shiny;
                this.captainOnly = other.captainOnly;
                this.weight = other.weight;
            }
        }

        public void normalize(String keyFallback) {
            if (species == null || species.trim().isEmpty()) {
                species = keyFallback != null ? keyFallback.trim() : "";
            } else {
                species = species.trim();
            }
            form = form == null ? "" : form.trim();
            ability = ability == null ? "" : ability.trim();
            nature = nature == null ? "" : nature.trim();
            heldItem = heldItem == null ? "" : heldItem.trim();
            moves = moves == null ? new ArrayList<>() : new ArrayList<>(moves);
            ivs = ivs == null ? new LinkedHashMap<>() : new LinkedHashMap<>(ivs);
            evs = evs == null ? new LinkedHashMap<>() : new LinkedHashMap<>(evs);
            if (weight <= 0.0 || Double.isNaN(weight) || Double.isInfinite(weight)) {
                weight = 1.0;
            }
        }

        public LoadoutEntry copy() {
            return new LoadoutEntry(this);
        }
    }

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Type TIER_MAP_TYPE = new TypeToken<Map<String, LoadoutEntry>>() {}.getType();
    private static volatile LoadoutRepository defaultInstance;

    private final Path loadoutsDir;
    private final Gson gson;
    private final boolean syncGlobalConfig;
    private final Map<DraftTier, Map<String, LoadoutEntry>> byTier = new EnumMap<>(DraftTier.class);

    public LoadoutRepository() {
        this(ModPaths.loadoutsDir(), createGson(), true);
    }

    public LoadoutRepository(Path loadoutsDir) {
        this(loadoutsDir, createGson(), false);
    }

    public LoadoutRepository(Path loadoutsDir, Gson gson, boolean syncGlobalConfig) {
        this.loadoutsDir = loadoutsDir;
        this.gson = gson != null ? gson : createGson();
        this.syncGlobalConfig = syncGlobalConfig;
        for (DraftTier tier : DraftTier.values()) {
            byTier.put(tier, new LinkedHashMap<>());
        }
    }

    private static Gson createGson() {
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    }

    public static synchronized LoadoutRepository getDefault() {
        if (defaultInstance == null) {
            defaultInstance = new LoadoutRepository();
            defaultInstance.loadAll();
        }
        return defaultInstance;
    }

    static synchronized LoadoutRepository loadIntoConfig(Path loadoutsDirPath, Gson gson) {
        LoadoutRepository repo = new LoadoutRepository(loadoutsDirPath, gson, true);
        repo.loadAll();
        defaultInstance = repo;
        return repo;
    }

    public Path getLoadoutsDir() {
        return loadoutsDir;
    }

    public synchronized void loadAll() {
        try {
            Files.createDirectories(loadoutsDir);
        } catch (Exception e) {
            LOGGER.error("[PokeDraft] Failed to create loadouts directory {}", loadoutsDir, e);
        }

        for (DraftTier tier : DraftTier.values()) {
            Path tierPath = tierFile(tier);
            if (!Files.exists(tierPath)) {
                Map<String, LoadoutEntry> sample = createDefaultSample();
                byTier.put(tier, sample);
                try {
                    saveTier(tier);
                } catch (Exception e) {
                    LOGGER.error("[PokeDraft] Failed to write default sample loadout file {}", tierPath.getFileName(), e);
                }
                continue;
            }

            try {
                String raw = Files.readString(tierPath, StandardCharsets.UTF_8);
                Map<String, LoadoutEntry> loaded = gson.fromJson(raw, TIER_MAP_TYPE);
                Map<String, LoadoutEntry> normalized = new LinkedHashMap<>();
                if (loaded != null) {
                    for (Map.Entry<String, LoadoutEntry> item : loaded.entrySet()) {
                        String key = item.getKey();
                        LoadoutEntry val = item.getValue();
                        if (key == null || key.trim().isEmpty() || val == null) {
                            continue;
                        }
                        LoadoutEntry copy = val.copy();
                        copy.normalize(key);
                        normalized.put(key.trim(), copy);
                    }
                }
                byTier.put(tier, normalized);
            } catch (Throwable e) {
                LOGGER.error("[PokeDraft] Failed to parse loadout file {} - backing up and resetting tier to empty map",
                        tierPath.getFileName(), e);
                ConfigManager.backupBrokenFile(tierPath);
                byTier.put(tier, new LinkedHashMap<>());
            }
        }

        syncConfigManagerMap();
    }

    public synchronized Map<String, LoadoutEntry> getEntries(DraftTier tier) {
        if (tier == null) {
            return Map.of();
        }
        Map<String, LoadoutEntry> source = byTier.get(tier);
        Map<String, LoadoutEntry> copy = new LinkedHashMap<>();
        if (source != null) {
            for (Map.Entry<String, LoadoutEntry> e : source.entrySet()) {
                copy.put(e.getKey(), e.getValue().copy());
            }
        }
        return copy;
    }

    public synchronized Optional<LoadoutEntry> getEntry(DraftTier tier, String keyOrSpecies) {
        String key = findKey(tier, keyOrSpecies);
        if (key == null) {
            return Optional.empty();
        }
        LoadoutEntry found = byTier.get(tier).get(key);
        return found != null ? Optional.of(found.copy()) : Optional.empty();
    }

    public synchronized String findKey(DraftTier tier, String keyOrSpecies) {
        if (tier == null || keyOrSpecies == null || keyOrSpecies.trim().isEmpty()) {
            return null;
        }
        Map<String, LoadoutEntry> map = byTier.get(tier);
        if (map == null || map.isEmpty()) {
            return null;
        }
        String needle = keyOrSpecies.trim();
        if (map.containsKey(needle)) {
            return needle;
        }
        for (String k : map.keySet()) {
            if (k.equalsIgnoreCase(needle)) {
                return k;
            }
        }
        for (Map.Entry<String, LoadoutEntry> e : map.entrySet()) {
            if (e.getValue().species != null && e.getValue().species.equalsIgnoreCase(needle)) {
                return e.getKey();
            }
        }
        return null;
    }

    public synchronized String putEntry(DraftTier tier, String key, LoadoutEntry entry) {
        if (tier == null || entry == null) {
            throw new IllegalArgumentException("Tier and loadout entry are required");
        }
        String resolvedKey = (key != null && !key.trim().isEmpty()) ? key.trim() : entry.species;
        if (resolvedKey == null || resolvedKey.trim().isEmpty()) {
            throw new IllegalArgumentException("Loadout key or species is required");
        }
        resolvedKey = resolvedKey.trim();

        LoadoutEntry normalized = entry.copy();
        normalized.normalize(resolvedKey);

        Map<String, LoadoutEntry> map = byTier.get(tier);
        String existingKey = findExactKeyIgnoreCase(map, resolvedKey);
        if (existingKey != null && !existingKey.equals(resolvedKey)) {
            map.remove(existingKey);
        }
        map.put(resolvedKey, normalized);
        saveTier(tier);
        refreshDraftPool();
        return resolvedKey;
    }

    public synchronized Optional<String> cloneEntry(DraftTier tier, String sourceKeyOrSpecies, String requestedNewKey) {
        String resolvedSource = findKey(tier, sourceKeyOrSpecies);
        if (resolvedSource == null) {
            return Optional.empty();
        }
        LoadoutEntry source = byTier.get(tier).get(resolvedSource);
        if (source == null) {
            return Optional.empty();
        }
        Map<String, LoadoutEntry> map = byTier.get(tier);
        String candidate = (requestedNewKey != null && !requestedNewKey.trim().isEmpty())
                ? requestedNewKey.trim()
                : resolvedSource + "_copy";
        String uniqueKey = nextAvailableKey(map, candidate);

        LoadoutEntry cloned = source.copy();
        cloned.normalize(resolvedSource);
        map.put(uniqueKey, cloned);
        saveTier(tier);
        refreshDraftPool();
        return Optional.of(uniqueKey);
    }

    public synchronized boolean deleteEntry(DraftTier tier, String keyOrSpecies) {
        String resolvedKey = findKey(tier, keyOrSpecies);
        if (resolvedKey == null) {
            return false;
        }
        LoadoutEntry removed = byTier.get(tier).remove(resolvedKey);
        if (removed == null) {
            return false;
        }
        saveTier(tier);
        refreshDraftPool();
        return true;
    }

    public synchronized Optional<String> moveTier(DraftTier fromTier, String keyOrSpecies, DraftTier toTier) {
        if (fromTier == null || toTier == null) {
            return Optional.empty();
        }
        String resolvedKey = findKey(fromTier, keyOrSpecies);
        if (resolvedKey == null) {
            return Optional.empty();
        }
        if (fromTier == toTier) {
            return Optional.of(resolvedKey);
        }

        LoadoutEntry entry = byTier.get(fromTier).remove(resolvedKey);
        if (entry == null) {
            return Optional.empty();
        }
        Map<String, LoadoutEntry> targetMap = byTier.get(toTier);
        String collisionKey = findExactKeyIgnoreCase(targetMap, resolvedKey);
        if (collisionKey != null && !collisionKey.equals(resolvedKey)) {
            targetMap.remove(collisionKey);
        }
        targetMap.put(resolvedKey, entry.copy());

        saveTier(fromTier);
        saveTier(toTier);
        refreshDraftPool();
        return Optional.of(resolvedKey);
    }

    public synchronized void saveTier(DraftTier tier) {
        if (tier == null) {
            return;
        }
        Map<String, LoadoutEntry> data = byTier.get(tier);
        if (data == null) {
            data = Map.of();
        }
        try {
            ConfigManager.writeAtomically(tierFile(tier), gson.toJson(data));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to save loadout tier " + tier.getKey(), e);
        }
    }

    public synchronized void refreshDraftPool() {
        syncConfigManagerMap();
        DraftPoolManager.invalidateCache();
        try {
            if (ServerLifecycleHooks.getCurrentServer() != null) {
                DraftPoolManager.rebuildPools();
            }
        } catch (Throwable t) {
            LOGGER.error("[PokeDraft] Failed to rebuild draft pools after loadout update", t);
        }
    }

    private void syncConfigManagerMap() {
        if (!syncGlobalConfig) {
            return;
        }
        Map<String, Map<String, ConfigManager.PokemonLoadout>> synced = new LinkedHashMap<>();
        for (DraftTier tier : DraftTier.values()) {
            Map<String, ConfigManager.PokemonLoadout> tierCopy = new LinkedHashMap<>();
            Map<String, LoadoutEntry> source = byTier.get(tier);
            if (source != null) {
                for (Map.Entry<String, LoadoutEntry> entry : source.entrySet()) {
                    tierCopy.put(entry.getKey(), entry.getValue().copy());
                }
            }
            synced.put(tier.getKey(), tierCopy);
        }
        ConfigManager.tierLoadouts.clear();
        ConfigManager.tierLoadouts.putAll(synced);
    }

    private Path tierFile(DraftTier tier) {
        return loadoutsDir.resolve(tier.getKey() + ".json");
    }

    private static String findExactKeyIgnoreCase(Map<String, LoadoutEntry> map, String key) {
        for (String existing : map.keySet()) {
            if (existing.equalsIgnoreCase(key)) {
                return existing;
            }
        }
        return null;
    }

    private static String nextAvailableKey(Map<String, LoadoutEntry> map, String base) {
        if (findExactKeyIgnoreCase(map, base) == null) {
            return base;
        }
        int suffix = 2;
        while (findExactKeyIgnoreCase(map, base + "_" + suffix) != null) {
            suffix++;
        }
        return base + "_" + suffix;
    }

    private static Map<String, LoadoutEntry> createDefaultSample() {
        Map<String, LoadoutEntry> sample = new LinkedHashMap<>();
        LoadoutEntry entry = new LoadoutEntry();
        entry.species = "Garchomp";
        entry.form = "";
        entry.moves = new ArrayList<>(List.of("Earthquake", "Outrage", "Swords Dance", "Stone Edge"));
        entry.ability = "Rough Skin";
        entry.nature = "Jolly";
        entry.heldItem = "pixelmon:life_orb";
        entry.ivs = new LinkedHashMap<>(Map.of("hp", 31, "attack", 31, "defense", 31, "spatk", 31, "spdef", 31, "speed", 31));
        entry.evs = new LinkedHashMap<>(Map.of("attack", 252, "speed", 252, "hp", 4));
        entry.shiny = false;
        entry.captainOnly = false;
        entry.weight = 1.0;
        sample.put("Garchomp", entry);
        return sample;
    }
}
