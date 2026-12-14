package com.rarecandy.pokedraft.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.rarecandy.pokedraft.draft.DraftPoolManager;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.draft.TierPreset;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.model.Arena;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.FileWriter;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ConfigManager {
    private static final DateTimeFormatter BROKEN_TS_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    public static int lowPlayersRequired = 2;
    public static int mediumPlayersRequired = 2;
    public static int highPlayersRequired = 2;

    public static int lowBet = 1000;
    public static int mediumBet = 5000;
    public static int highBet = 10000;

    public static double firstPlaceCut = 60.0;
    public static double secondPlaceCut = 30.0;
    public static double thirdPlaceCut = 10.0;
    public static double houseCutPercent = 0.0;

    public static int shinyChance = 4096;
    public static boolean sendRestoreMessage = true;
    public static String economyProvider = "auto";
    public static String currencySymbol = "$";
    public static String dbUrl = ModPaths.defaultSqliteUrl();
    public static String dbUser = "root";
    public static String dbPass = "password";

    public static boolean schedulerEnabled = false;
    public static String schedulerMode = "interval";
    public static int schedulerIntervalMinutes = 120;
    public static List<String> schedulerFixedTimes = createDefaultFixedTimes();
    public static String schedulerTimezone = "UTC";
    public static List<String> schedulerCupRotation = createDefaultCupRotation();
    public static int schedulerMinOnlinePlayers = 2;

    public static boolean discordWebhookEnabled = false;
    public static String discordWebhookUrl = "";
    public static boolean discordAnnounceCountdown = true;
    public static boolean discordAnnounceWinner = true;
    public static String discordServerName = "PokeDraft Arena";
    public static int discordEmbedColor = 16498468;

    public static int captainMinBst = 580;
    public static int standardMinBst = 420;
    public static int lobbyCountdownSeconds = 300;
    public static List<Integer> lobbyBroadcastMilestones = createDefaultMilestones();
    public static boolean autoStartAtMinPlayers = true;
    public static int draftTimeoutSeconds = 120;
    public static int draftRerollTokens = 1;
    public static int previewSeconds = 15;
    public static int interRoundSeconds = 10;
    public static int reconnectGraceSeconds = 15;
    public static int offlineMatchGraceSeconds = 30;
    public static int inBattleDisconnectGraceSeconds = 15;
    public static int maxBattleDurationSeconds = 360;
    public static int battleTurnTimeSeconds = 45;
    public static boolean revealOpponentSets = false;
    public static boolean allowSameIpJoin = true;
    public static List<String> blockedCommands = createDefaultBlockedCommands();
    public static Map<String, Double> captainTierWeights = createDefaultCaptainWeights();
    public static Map<String, Double> standardTierWeights = createDefaultStandardWeights();
    public static String draftPoolMode = "hybrid";
    public static boolean enforceTierBstRanges = true;
    public static Map<String, int[]> tierBstRanges = createDefaultTierBstRanges();
    public static List<String> speciesBlacklist = new ArrayList<>();
    public static List<String> captainWhitelist = new ArrayList<>();

    public static List<String> lowTierLore = new ArrayList<>();
    public static List<String> mediumTierLore = new ArrayList<>();
    public static List<String> highTierLore = new ArrayList<>();

    public static List<Arena> arenas = new ArrayList<>();
    public static Map<String, List<String>> rewards = new HashMap<>();

    public static Map<String, Map<String, PokemonLoadout>> tierLoadouts = new HashMap<>();
    public static Map<String, TierPreset> tierPresets = TierPreset.createDefaults();
    public static GuiThemeConfig guiTheme = GuiThemeConfig.createDefault();

    public static class PokemonLoadout {
        public String species = "";
        public String form = "";
        public List<String> moves = new ArrayList<>();
        public String ability = "";
        public String nature = "";
        public String heldItem = "";
        public Map<String, Integer> ivs = new HashMap<>();
        public Map<String, Integer> evs = new HashMap<>();
        public boolean shiny = false;
        public boolean captainOnly = false;
        public double weight = 1.0;
    }

    private static List<Integer> createDefaultMilestones() {
        return new ArrayList<>(List.of(300, 180, 60, 30, 10));
    }

    private static List<String> createDefaultFixedTimes() {
        return new ArrayList<>(List.of("12:00", "16:00", "20:00"));
    }

    private static List<String> createDefaultCupRotation() {
        return new ArrayList<>(List.of("low", "medium", "high"));
    }

    private static List<String> createDefaultBlockedCommands() {
        return new ArrayList<>(List.of(
                "pc", "gts", "trade", "poketrade", "ah", "ec", "enderchest",
                "home", "tpa", "tp", "spawn", "warp", "pokeheal"
        ));
    }

    private static Map<String, Double> createDefaultCaptainWeights() {
        Map<String, Double> weights = new LinkedHashMap<>();
        weights.put(DraftTier.IRON.getKey(), 0.0);
        weights.put(DraftTier.EMERALD.getKey(), 0.15);
        weights.put(DraftTier.SAPPHIRE.getKey(), 0.35);
        weights.put(DraftTier.AMETHYST.getKey(), 0.35);
        weights.put(DraftTier.APEX.getKey(), 0.15);
        return weights;
    }

    private static Map<String, Double> createDefaultStandardWeights() {
        Map<String, Double> weights = new LinkedHashMap<>();
        weights.put(DraftTier.IRON.getKey(), 0.35);
        weights.put(DraftTier.EMERALD.getKey(), 0.30);
        weights.put(DraftTier.SAPPHIRE.getKey(), 0.20);
        weights.put(DraftTier.AMETHYST.getKey(), 0.12);
        weights.put(DraftTier.APEX.getKey(), 0.03);
        return weights;
    }

    private static Yaml createYaml() {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setPrettyFlow(true);
        options.setIndent(2);
        return new Yaml(options);
    }

    public static void load() {
        loadConfig();
    }

    public static void loadConfig() {
        ModPaths.ensureDirectoriesAndMigrate();
        loadFromDirectory(ModPaths.rootDir());
    }

    public static void loadConfig(File ignoredFolder) {
        loadConfig();
    }

    public static void loadFromDirectory(Path rootDir) {
        try {
            Files.createDirectories(rootDir);
            Files.createDirectories(rootDir.resolve("loadouts"));
        } catch (Exception e) {
            e.printStackTrace();
        }

        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        loadGuiTheme(rootDir.resolve("gui_theme.json"), gson);
        loadTierPresets(rootDir.resolve("tier_presets.json"), gson);
        loadTierLoadouts(rootDir.resolve("loadouts"), gson);

        Path mainYamlPath = rootDir.resolve("pokedraft.yml");
        Yaml yaml = createYaml();
        Map<String, Object> defaults = createDefaultYamlMap();

        if (!Files.exists(mainYamlPath)) {
            applyYamlMap(defaults);
            try {
                writeAtomically(mainYamlPath, buildOrganizedYaml());
            } catch (Exception e) {
                e.printStackTrace();
            }
            DraftPoolManager.invalidateCache();
            return;
        }

        try {
            String rawYaml = Files.readString(mainYamlPath, StandardCharsets.UTF_8);
            Object loadedObj = yaml.load(rawYaml);
            if (!(loadedObj instanceof Map<?, ?>)) {
                throw new IllegalStateException("Top-level YAML value must be a mapping");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> parsedMap = new LinkedHashMap<>((Map<String, Object>) loadedObj);
            boolean changed = mergeMissingYamlKeys(parsedMap, defaults);
            applyYamlMap(parsedMap);
            if (changed) {
                writeAtomically(mainYamlPath, buildOrganizedYaml());
            }
        } catch (Exception e) {
            System.err.println("[PokeDraft] Failed to parse pokedraft.yml: " + e.getMessage());
            e.printStackTrace();
            backupBrokenFile(mainYamlPath);
            applyYamlMap(defaults);
        }

        DraftPoolManager.invalidateCache();
    }

    public static Map<String, Object> createDefaultYamlMap() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("lowPlayersRequired", 2);
        data.put("mediumPlayersRequired", 2);
        data.put("highPlayersRequired", 2);

        data.put("lowBet", 1000);
        data.put("mediumBet", 5000);
        data.put("highBet", 10000);

        data.put("firstPlaceCut", 60.0);
        data.put("secondPlaceCut", 30.0);
        data.put("thirdPlaceCut", 10.0);
        data.put("houseCutPercent", 0.0);

        data.put("schedulerEnabled", false);
        data.put("schedulerMode", "interval");
        data.put("schedulerIntervalMinutes", 120);
        data.put("schedulerFixedTimes", createDefaultFixedTimes());
        data.put("schedulerTimezone", "UTC");
        data.put("schedulerCupRotation", createDefaultCupRotation());
        data.put("schedulerMinOnlinePlayers", 2);

        data.put("discordWebhookEnabled", false);
        data.put("discordWebhookUrl", "");
        data.put("discordAnnounceCountdown", true);
        data.put("discordAnnounceWinner", true);
        data.put("discordServerName", "PokeDraft Arena");
        data.put("discordEmbedColor", 16498468);

        data.put("shinyChance", 4096);
        data.put("sendRestoreMessage", true);
        data.put("economyProvider", "auto");
        data.put("currencySymbol", "$");
        data.put("dbUrl", ModPaths.defaultSqliteUrl());
        data.put("dbUser", "root");
        data.put("dbPass", "password");

        data.put("captainMinBst", 580);
        data.put("standardMinBst", 420);
        data.put("lobbyCountdownSeconds", 300);
        data.put("lobbyBroadcastMilestones", createDefaultMilestones());
        data.put("autoStartAtMinPlayers", true);
        data.put("draftTimeoutSeconds", 120);
        data.put("draftRerollTokens", 1);
        data.put("previewSeconds", 15);
        data.put("interRoundSeconds", 10);
        data.put("reconnectGraceSeconds", 15);
        data.put("offlineMatchGraceSeconds", 30);
        data.put("inBattleDisconnectGraceSeconds", 15);
        data.put("maxBattleDurationSeconds", 360);
        data.put("battleTurnTimeSeconds", 45);
        data.put("revealOpponentSets", false);
        data.put("allowSameIpJoin", true);
        data.put("blockedCommands", createDefaultBlockedCommands());
        data.put("captainTierWeights", createDefaultCaptainWeights());
        data.put("standardTierWeights", createDefaultStandardWeights());
        data.put("draftPoolMode", "hybrid");
        data.put("enforceTierBstRanges", true);
        data.put("tierBstRanges", createDefaultTierBstYamlMap());
        data.put("speciesBlacklist", new ArrayList<String>());
        data.put("captainWhitelist", new ArrayList<String>());

        data.put("lowTierLore", new ArrayList<>(List.of("§7Entry Fee: §a%amount%", "§7A casual PokeDraft tournament for beginners.", "§7Draft 6 randomized Pokémon & battle!", "", "§eClick to pay entry fee and enter queue!")));
        data.put("mediumTierLore", new ArrayList<>(List.of("§7Entry Fee: §6%amount%", "§7Higher stakes, better overall rewards.", "§7Test your drafting skill against seasoned trainers!", "", "§eClick to pay entry fee and enter queue!")));
        data.put("highTierLore", new ArrayList<>(List.of("§7Entry Fee: §c%amount%", "§7High stakes tournament for ultimate glory.", "§7Massive rewards and top-tier bragging rights!", "", "§eClick to pay entry fee and enter queue!")));

        Map<String, Object> arena1 = new LinkedHashMap<>();
        arena1.put("name", "Arena 1");
        arena1.put("dimension", "minecraft:overworld");
        arena1.put("p1x", 100.5);
        arena1.put("p1y", 70.0);
        arena1.put("p1z", 100.5);
        arena1.put("p2x", 120.5);
        arena1.put("p2y", 70.0);
        arena1.put("p2z", 100.5);
        List<Map<String, Object>> defaultArenas = new ArrayList<>();
        defaultArenas.add(arena1);
        data.put("arenas", defaultArenas);

        Map<String, List<String>> defRewards = new LinkedHashMap<>();
        defRewards.put("low", new ArrayList<>(List.of("minecraft:give %player% pixelmon:rare_candy 1")));
        defRewards.put("medium", new ArrayList<>(List.of("minecraft:give %player% pixelmon:rare_candy 3")));
        defRewards.put("high", new ArrayList<>(List.of("minecraft:give %player% minecraft:diamond 5", "minecraft:give %player% pixelmon:master_ball 1")));
        data.put("rewards", defRewards);

        return data;
    }

    public static boolean mergeMissingYamlKeys(Map<String, Object> existing, Map<String, Object> defaults) {
        if (existing == null || defaults == null) {
            return false;
        }
        boolean changed = false;
        for (Map.Entry<String, Object> entry : defaults.entrySet()) {
            String key = entry.getKey();
            Object defaultVal = entry.getValue();
            if (!existing.containsKey(key) || existing.get(key) == null) {
                existing.put(key, copyYamlValue(defaultVal));
                changed = true;
            } else if (!"rewards".equals(key)
                    && existing.get(key) instanceof Map<?, ?> rawExistingMap
                    && defaultVal instanceof Map<?, ?> rawDefaultMap) {
                @SuppressWarnings("unchecked")
                Map<Object, Object> targetNested = (Map<Object, Object>) rawExistingMap;
                @SuppressWarnings("unchecked")
                Map<Object, Object> defaultNested = (Map<Object, Object>) rawDefaultMap;
                if (mergeNestedMap(targetNested, defaultNested)) {
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static boolean mergeNestedMap(Map<Object, Object> existing, Map<Object, Object> defaults) {
        boolean changed = false;
        for (Map.Entry<Object, Object> entry : defaults.entrySet()) {
            Object key = entry.getKey();
            Object defaultVal = entry.getValue();
            if (!existing.containsKey(key) || existing.get(key) == null) {
                existing.put(key, copyYamlValue(defaultVal));
                changed = true;
            } else if (existing.get(key) instanceof Map<?, ?> rawExistingChild && defaultVal instanceof Map<?, ?> rawDefaultChild) {
                @SuppressWarnings("unchecked")
                Map<Object, Object> targetChild = (Map<Object, Object>) rawExistingChild;
                @SuppressWarnings("unchecked")
                Map<Object, Object> defaultChild = (Map<Object, Object>) rawDefaultChild;
                if (mergeNestedMap(targetChild, defaultChild)) {
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static Object copyYamlValue(Object val) {
        if (val instanceof Map<?, ?> map) {
            Map<Object, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                copy.put(entry.getKey(), copyYamlValue(entry.getValue()));
            }
            return copy;
        }
        if (val instanceof List<?> list) {
            List<Object> copy = new ArrayList<>(list.size());
            for (Object item : list) {
                copy.add(copyYamlValue(item));
            }
            return copy;
        }
        return val;
    }

    @SuppressWarnings("unchecked")
    private static void applyYamlMap(Map<String, Object> data) {
        lowPlayersRequired = ((Number) data.getOrDefault("lowPlayersRequired", 2)).intValue();
        mediumPlayersRequired = ((Number) data.getOrDefault("mediumPlayersRequired", 2)).intValue();
        highPlayersRequired = ((Number) data.getOrDefault("highPlayersRequired", 2)).intValue();

        lowBet = ((Number) data.getOrDefault("lowBet", 1000)).intValue();
        mediumBet = ((Number) data.getOrDefault("mediumBet", 5000)).intValue();
        highBet = ((Number) data.getOrDefault("highBet", 10000)).intValue();

        firstPlaceCut = ((Number) data.getOrDefault("firstPlaceCut", 60.0)).doubleValue();
        secondPlaceCut = ((Number) data.getOrDefault("secondPlaceCut", 30.0)).doubleValue();
        thirdPlaceCut = ((Number) data.getOrDefault("thirdPlaceCut", 10.0)).doubleValue();
        double rawHouseCut = ((Number) data.getOrDefault("houseCutPercent", 0.0)).doubleValue();
        houseCutPercent = Math.max(0.0, Math.min(50.0, rawHouseCut));

        schedulerEnabled = Boolean.TRUE.equals(data.get("schedulerEnabled"));
        Object rawSchedMode = data.get("schedulerMode");
        schedulerMode = rawSchedMode != null ? rawSchedMode.toString().trim().toLowerCase() : "interval";
        if (!schedulerMode.equals("interval") && !schedulerMode.equals("fixed_times")) {
            schedulerMode = "interval";
        }
        schedulerIntervalMinutes = Math.max(1, ((Number) data.getOrDefault("schedulerIntervalMinutes", 120)).intValue());
        List<String> parsedFixedTimes = parseStringListPreserveCase(data.get("schedulerFixedTimes"));
        schedulerFixedTimes = parsedFixedTimes.isEmpty() && !data.containsKey("schedulerFixedTimes")
                ? createDefaultFixedTimes()
                : parsedFixedTimes;
        Object rawTz = data.get("schedulerTimezone");
        schedulerTimezone = rawTz != null && !rawTz.toString().isBlank() ? rawTz.toString().trim() : "UTC";
        List<String> parsedRotation = parseStringList(data.get("schedulerCupRotation"));
        schedulerCupRotation = parsedRotation.isEmpty() ? createDefaultCupRotation() : parsedRotation;
        schedulerMinOnlinePlayers = Math.max(1, ((Number) data.getOrDefault("schedulerMinOnlinePlayers", 2)).intValue());

        discordWebhookEnabled = Boolean.TRUE.equals(data.get("discordWebhookEnabled"));
        Object rawWebhook = data.get("discordWebhookUrl");
        discordWebhookUrl = rawWebhook != null ? rawWebhook.toString().trim() : "";
        discordAnnounceCountdown = !data.containsKey("discordAnnounceCountdown") || Boolean.TRUE.equals(data.get("discordAnnounceCountdown"));
        discordAnnounceWinner = !data.containsKey("discordAnnounceWinner") || Boolean.TRUE.equals(data.get("discordAnnounceWinner"));
        Object rawServerName = data.get("discordServerName");
        discordServerName = rawServerName != null && !rawServerName.toString().isBlank()
                ? rawServerName.toString()
                : "PokeDraft Arena";
        discordEmbedColor = ((Number) data.getOrDefault("discordEmbedColor", 16498468)).intValue();

        shinyChance = ((Number) data.getOrDefault("shinyChance", 4096)).intValue();
        sendRestoreMessage = !data.containsKey("sendRestoreMessage") || Boolean.TRUE.equals(data.get("sendRestoreMessage"));

        Object rawProvider = data.get("economyProvider");
        economyProvider = rawProvider != null ? rawProvider.toString().trim() : "auto";
        if (economyProvider.isEmpty()) {
            economyProvider = "auto";
        }
        Object rawCurrency = data.get("currencySymbol");
        currencySymbol = rawCurrency != null ? rawCurrency.toString() : "$";
        if (currencySymbol.isEmpty()) {
            currencySymbol = "$";
        }

        captainMinBst = ((Number) data.getOrDefault("captainMinBst", 580)).intValue();
        standardMinBst = ((Number) data.getOrDefault("standardMinBst", 420)).intValue();
        lobbyCountdownSeconds = ((Number) data.getOrDefault("lobbyCountdownSeconds", 300)).intValue();
        lobbyBroadcastMilestones = parseIntegerList(data.get("lobbyBroadcastMilestones"), createDefaultMilestones());
        autoStartAtMinPlayers = !data.containsKey("autoStartAtMinPlayers") || Boolean.TRUE.equals(data.get("autoStartAtMinPlayers"));
        draftTimeoutSeconds = ((Number) data.getOrDefault("draftTimeoutSeconds", 120)).intValue();
        int rawRerollTokens = ((Number) data.getOrDefault("draftRerollTokens", 1)).intValue();
        draftRerollTokens = Math.max(0, Math.min(5, rawRerollTokens));
        Object previewObj = data.containsKey("previewSeconds") ? data.get("previewSeconds") : data.get("teamPreviewSeconds");
        previewSeconds = previewObj instanceof Number num ? num.intValue() : 15;
        interRoundSeconds = ((Number) data.getOrDefault("interRoundSeconds", 10)).intValue();
        reconnectGraceSeconds = ((Number) data.getOrDefault("reconnectGraceSeconds", 15)).intValue();
        offlineMatchGraceSeconds = ((Number) data.getOrDefault("offlineMatchGraceSeconds", 30)).intValue();
        inBattleDisconnectGraceSeconds = ((Number) data.getOrDefault("inBattleDisconnectGraceSeconds", 15)).intValue();
        maxBattleDurationSeconds = ((Number) data.getOrDefault("maxBattleDurationSeconds", 360)).intValue();
        battleTurnTimeSeconds = ((Number) data.getOrDefault("battleTurnTimeSeconds", 45)).intValue();
        revealOpponentSets = Boolean.TRUE.equals(data.get("revealOpponentSets"));
        allowSameIpJoin = !data.containsKey("allowSameIpJoin") || Boolean.TRUE.equals(data.get("allowSameIpJoin"));

        List<String> parsedBlocked = parseStringList(data.get("blockedCommands"));
        blockedCommands = parsedBlocked.isEmpty() && !data.containsKey("blockedCommands")
                ? createDefaultBlockedCommands()
                : parsedBlocked;
        captainTierWeights = parseWeightMap(data.get("captainTierWeights"), createDefaultCaptainWeights());
        standardTierWeights = parseWeightMap(data.get("standardTierWeights"), createDefaultStandardWeights());
        Object rawPoolMode = data.get("draftPoolMode");
        draftPoolMode = normalizeDraftPoolMode(rawPoolMode != null ? rawPoolMode.toString() : "hybrid");
        enforceTierBstRanges = !data.containsKey("enforceTierBstRanges") || Boolean.TRUE.equals(data.get("enforceTierBstRanges"));
        tierBstRanges = parseTierBstRanges(data.get("tierBstRanges"));
        speciesBlacklist = parseStringList(data.get("speciesBlacklist"));
        captainWhitelist = parseStringList(data.get("captainWhitelist"));

        lowTierLore = data.get("lowTierLore") instanceof List<?> ? new ArrayList<>((List<String>) data.get("lowTierLore")) : new ArrayList<>();
        mediumTierLore = data.get("mediumTierLore") instanceof List<?> ? new ArrayList<>((List<String>) data.get("mediumTierLore")) : new ArrayList<>();
        highTierLore = data.get("highTierLore") instanceof List<?> ? new ArrayList<>((List<String>) data.get("highTierLore")) : new ArrayList<>();

        String loadedDbUrl = (String) data.getOrDefault("dbUrl", ModPaths.defaultSqliteUrl());
        dbUrl = (loadedDbUrl == null || loadedDbUrl.trim().isEmpty())
                ? ModPaths.defaultSqliteUrl()
                : loadedDbUrl.trim();
        dbUser = (String) data.getOrDefault("dbUser", "root");
        dbPass = (String) data.getOrDefault("dbPass", "password");

        arenas.clear();
        if (data.get("arenas") instanceof List<?> rawArenaList) {
            for (Object entryObj : rawArenaList) {
                if (!(entryObj instanceof Map<?, ?> rawArena)) {
                    continue;
                }
                Map<String, Object> a = (Map<String, Object>) rawArena;
                if (!(a.get("p1x") instanceof Number p1x)
                        || !(a.get("p1y") instanceof Number p1y)
                        || !(a.get("p1z") instanceof Number p1z)
                        || !(a.get("p2x") instanceof Number p2x)
                        || !(a.get("p2y") instanceof Number p2y)
                        || !(a.get("p2z") instanceof Number p2z)) {
                    continue;
                }
                boolean hasSpec = Boolean.TRUE.equals(a.get("hasSpec"))
                        || ((a.containsKey("specx") || a.containsKey("specX"))
                                && (a.containsKey("specy") || a.containsKey("specY"))
                                && (a.containsKey("specz") || a.containsKey("specZ")));
                Object rawSpecX = a.containsKey("specx") ? a.get("specx") : a.get("specX");
                Object rawSpecY = a.containsKey("specy") ? a.get("specy") : a.get("specY");
                Object rawSpecZ = a.containsKey("specz") ? a.get("specz") : a.get("specZ");
                double specX = rawSpecX instanceof Number n ? n.doubleValue() : 0.0;
                double specY = rawSpecY instanceof Number n ? n.doubleValue() : 0.0;
                double specZ = rawSpecZ instanceof Number n ? n.doubleValue() : 0.0;
                String name = a.get("name") != null ? a.get("name").toString() : "Arena";
                String dimension = a.get("dimension") != null ? a.get("dimension").toString() : "minecraft:overworld";
                arenas.add(new Arena(
                        name, dimension,
                        p1x.doubleValue(), p1y.doubleValue(), p1z.doubleValue(),
                        p2x.doubleValue(), p2y.doubleValue(), p2z.doubleValue(),
                        hasSpec, specX, specY, specZ
                ));
            }
        }

        if (data.get("rewards") instanceof Map<?, ?> rawRewards) {
            rewards = (Map<String, List<String>>) rawRewards;
        } else {
            rewards = new HashMap<>();
        }
    }

    private static void loadGuiTheme(Path themePath, Gson gson) {
        GuiThemeConfig defaults = GuiThemeConfig.createDefault();
        JsonObject defaultObj = gson.toJsonTree(defaults).getAsJsonObject();

        if (!Files.exists(themePath)) {
            try {
                writeAtomically(themePath, gson.toJson(defaultObj));
            } catch (Exception e) {
                e.printStackTrace();
            }
            guiTheme = defaults;
            return;
        }

        try {
            String raw = Files.readString(themePath, StandardCharsets.UTF_8);
            JsonElement parsedEl = JsonParser.parseString(raw);
            if (!parsedEl.isJsonObject()) {
                throw new IllegalStateException("gui_theme.json root must be a JSON object");
            }
            JsonObject targetObj = parsedEl.getAsJsonObject();
            boolean changed = GuiThemeConfig.upgradeLegacyThemeJson(targetObj);
            if (GuiThemeConfig.deepMergeMissing(targetObj, defaultObj)) {
                changed = true;
            }
            GuiThemeConfig loaded = gson.fromJson(targetObj, GuiThemeConfig.class);
            guiTheme = loaded != null ? loaded : defaults;
            if (changed) {
                writeAtomically(themePath, gson.toJson(targetObj));
            }
        } catch (Exception e) {
            System.err.println("[PokeDraft] Failed to parse gui_theme.json: " + e.getMessage());
            e.printStackTrace();
            backupBrokenFile(themePath);
            guiTheme = defaults;
        }
    }

    private static void loadTierPresets(Path presetsPath, Gson gson) {
        Map<String, TierPreset> defaults = TierPreset.createDefaults();
        JsonObject defaultObj = gson.toJsonTree(defaults).getAsJsonObject();

        if (!Files.exists(presetsPath)) {
            try {
                writeAtomically(presetsPath, gson.toJson(defaultObj));
            } catch (Exception e) {
                e.printStackTrace();
            }
            tierPresets = defaults;
            return;
        }

        try {
            String raw = Files.readString(presetsPath, StandardCharsets.UTF_8);
            JsonElement parsedEl = JsonParser.parseString(raw);
            if (!parsedEl.isJsonObject()) {
                throw new IllegalStateException("tier_presets.json root must be a JSON object");
            }
            JsonObject targetObj = parsedEl.getAsJsonObject();
            boolean changed = GuiThemeConfig.deepMergeMissing(targetObj, defaultObj);
            Type type = new TypeToken<Map<String, TierPreset>>() {}.getType();
            Map<String, TierPreset> loaded = gson.fromJson(targetObj, type);
            Map<String, TierPreset> merged = new LinkedHashMap<>(defaults);
            if (loaded != null) {
                for (Map.Entry<String, TierPreset> entry : loaded.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null) {
                        merged.put(entry.getKey().toLowerCase(), entry.getValue());
                    }
                }
            }
            tierPresets = merged;
            if (changed) {
                writeAtomically(presetsPath, gson.toJson(targetObj));
            }
        } catch (Exception e) {
            System.err.println("[PokeDraft] Failed to parse tier_presets.json: " + e.getMessage());
            e.printStackTrace();
            backupBrokenFile(presetsPath);
            tierPresets = defaults;
        }
    }

    private static void loadTierLoadouts(Path loadoutsDirPath, Gson gson) {
        LoadoutRepository.loadIntoConfig(loadoutsDirPath, gson);
    }

    static void writeAtomically(Path target, String content) throws Exception {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.writeString(tmp, content, StandardCharsets.UTF_8);
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static void backupBrokenFile(Path source) {
        if (source == null || !Files.exists(source)) {
            return;
        }
        try {
            String ts = BROKEN_TS_FORMAT.format(LocalDateTime.now());
            Path backup = source.resolveSibling(source.getFileName() + ".broken-" + ts);
            Files.copy(source, backup, StandardCopyOption.REPLACE_EXISTING);
            System.err.println("[PokeDraft] Preserved broken config backup at: " + backup);
        } catch (Exception copyErr) {
            System.err.println("[PokeDraft] Failed to create broken config backup for " + source + ": " + copyErr.getMessage());
        }
    }

    private static Map<String, Double> parseWeightMap(Object raw, Map<String, Double> fallback) {
        Map<String, Double> result = new LinkedHashMap<>(fallback);
        if (raw instanceof Map<?, ?> rawMap) {
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                if (entry.getKey() != null && entry.getValue() instanceof Number num) {
                    result.put(entry.getKey().toString().toLowerCase(), num.doubleValue());
                }
            }
        }
        return result;
    }

    private static List<Integer> parseIntegerList(Object raw, List<Integer> fallback) {
        if (!(raw instanceof List<?> rawList)) {
            return new ArrayList<>(fallback);
        }
        List<Integer> result = new ArrayList<>();
        for (Object item : rawList) {
            if (item instanceof Number num) {
                result.add(num.intValue());
            }
        }
        return result.isEmpty() ? new ArrayList<>(fallback) : result;
    }

    private static List<String> parseStringList(Object raw) {
        List<String> list = new ArrayList<>();
        if (raw instanceof List<?> rawList) {
            for (Object item : rawList) {
                if (item != null) {
                    list.add(item.toString().trim().toLowerCase());
                }
            }
        }
        return list;
    }

    private static List<String> parseStringListPreserveCase(Object raw) {
        List<String> list = new ArrayList<>();
        if (raw instanceof List<?> rawList) {
            for (Object item : rawList) {
                if (item != null) {
                    list.add(item.toString().trim());
                }
            }
        }
        return list;
    }

    public static TierPreset getTierPreset(DraftTier tier) {
        String key = tier.getKey();
        TierPreset preset = tierPresets.get(key);
        if (preset == null) {
            preset = TierPreset.createDefaults().get(key);
        }
        return preset;
    }

    public static PokemonLoadout getLoadout(DraftTier tier, String speciesName) {
        if (tier == null || speciesName == null) {
            return null;
        }
        Map<String, PokemonLoadout> tierMap = tierLoadouts.get(tier.getKey());
        if (tierMap == null) {
            return null;
        }
        PokemonLoadout exact = tierMap.get(speciesName);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, PokemonLoadout> entry : tierMap.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(speciesName)) {
                return entry.getValue();
            }
        }
        return null;
    }

    public static void save() {
        saveConfig();
    }

    public static void saveConfig() {
        ModPaths.ensureDirectoriesAndMigrate();
        saveToPath(ModPaths.mainConfigFile());
    }

    public static void saveToPath(Path configPath) {
        try {
            writeAtomically(configPath, buildOrganizedYaml());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void saveConfig(File ignoredFolder) {
        saveConfig();
    }

    public static String buildOrganizedYaml() {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("# =============================================================================\n");
        sb.append("# PokeDraft Arena - Main Server Configuration (config/pokedraft/pokedraft.yml)\n");
        sb.append("# Edit values safely below and apply changes live with /pokedraft reload.\n");
        sb.append("# =============================================================================\n\n");

        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# 1. Economy & Prize Pool\n");
        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# Backend plugin to handle entry fees and payouts: \"auto\", \"vault\", \"essentials\", or \"pixelmon\".\n");
        sb.append("economyProvider: ").append(yamlQuote(economyProvider != null ? economyProvider : "auto")).append('\n');
        sb.append("# Currency prefix displayed before amounts in GUIs, chat, BossBars, and webhooks.\n");
        sb.append("currencySymbol: ").append(yamlQuote(currencySymbol != null ? currencySymbol : "$")).append('\n');
        sb.append("# Percentage deducted by the server from pots with 2+ participants (0.0 to 50.0).\n");
        sb.append("houseCutPercent: ").append(Math.max(0.0, Math.min(50.0, houseCutPercent))).append('\n');
        sb.append("# Entry fee charged for each cup tier.\n");
        sb.append("lowBet: ").append(lowBet).append('\n');
        sb.append("mediumBet: ").append(mediumBet).append('\n');
        sb.append("highBet: ").append(highBet).append('\n');
        sb.append("# Podium split weights normalized proportionally over active finishers (remainder goes to 1st).\n");
        sb.append("firstPlaceCut: ").append(firstPlaceCut).append('\n');
        sb.append("secondPlaceCut: ").append(secondPlaceCut).append('\n');
        sb.append("thirdPlaceCut: ").append(thirdPlaceCut).append("\n\n");

        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# 2. Queue, Lobby & Anti-Alt Protection\n");
        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# Minimum queued players needed in each tier before countdown begins automatically.\n");
        sb.append("lowPlayersRequired: ").append(lowPlayersRequired).append('\n');
        sb.append("mediumPlayersRequired: ").append(mediumPlayersRequired).append('\n');
        sb.append("highPlayersRequired: ").append(highPlayersRequired).append('\n');
        sb.append("# Automatically start the lobby countdown when a queue reaches its minimum player requirement.\n");
        sb.append("autoStartAtMinPlayers: ").append(autoStartAtMinPlayers).append('\n');
        sb.append("# Set false to prevent multiple accounts on the same IP from joining the same tournament.\n");
        sb.append("allowSameIpJoin: ").append(allowSameIpJoin).append('\n');
        sb.append("# Global BossBar countdown duration (seconds) before drafting locks.\n");
        sb.append("lobbyCountdownSeconds: ").append(lobbyCountdownSeconds).append('\n');
        sb.append("# Seconds remaining at which clickable server-wide countdown announcements are sent.\n");
        appendIntList(sb, "lobbyBroadcastMilestones", lobbyBroadcastMilestones);
        sb.append('\n');

        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# 3. Draft, Team Preview & Battle Timers\n");
        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# Total seconds each player has to pick all 6 Pokemon before auto-draft completes remaining picks.\n");
        sb.append("draftTimeoutSeconds: ").append(draftTimeoutSeconds).append('\n');
        sb.append("# Number of tactical team reroll tokens granted after drafting (0 = disabled).\n");
        sb.append("draftRerollTokens: ").append(Math.max(0, Math.min(5, draftRerollTokens))).append('\n');
        sb.append("# Duration (seconds) of the Team Preview & Lead selection screen before each match.\n");
        sb.append("previewSeconds: ").append(previewSeconds).append('\n');
        sb.append("# Pause (seconds) between tournament bracket rounds.\n");
        sb.append("interRoundSeconds: ").append(interRoundSeconds).append('\n');
        sb.append("# Turn timer (seconds) enforced inside Pixelmon tournament battles.\n");
        sb.append("battleTurnTimeSeconds: ").append(battleTurnTimeSeconds).append('\n');
        sb.append("# Sudden Death battle duration limit (seconds) before tiebreaker resolution runs.\n");
        sb.append("maxBattleDurationSeconds: ").append(maxBattleDurationSeconds).append('\n');
        sb.append("# Disconnect grace durations (seconds) during general tournament play, battle, and paired queue wait.\n");
        sb.append("reconnectGraceSeconds: ").append(reconnectGraceSeconds).append('\n');
        sb.append("inBattleDisconnectGraceSeconds: ").append(inBattleDisconnectGraceSeconds).append('\n');
        sb.append("offlineMatchGraceSeconds: ").append(offlineMatchGraceSeconds).append('\n');
        sb.append("# Reveal opponent held items, abilities, and movesets during pre-battle Team Preview.\n");
        sb.append("revealOpponentSets: ").append(revealOpponentSets).append('\n');
        sb.append("# Notify players in chat when their original inventory, party, and location are restored.\n");
        sb.append("sendRestoreMessage: ").append(sendRestoreMessage).append("\n\n");

        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# 4. Draft Pool, Tiers & Shiny Odds\n");
        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# Draft pool source mode: \"hybrid\" (custom first, default fills gaps), \"custom_only\" (only custom loadouts), \"default_only\" (ignore custom loadouts).\n");
        sb.append("draftPoolMode: ").append(yamlQuote(normalizeDraftPoolMode(draftPoolMode))).append('\n');
        sb.append("# Filter default pool rolls into each tier's configured [min, max] BST range (auto-widens if < 3 unused matches).\n");
        sb.append("enforceTierBstRanges: ").append(enforceTierBstRanges).append('\n');
        sb.append("# Per-tier BST [min, max] ranges used for default pool rolling and Draft Studio advisories.\n");
        appendTierBstRangesMap(sb, tierBstRanges);
        sb.append("# Minimum Base Stat Total required for Slot 1 Captain Pack and Slots 2-6 Standard Packs.\n");
        sb.append("captainMinBst: ").append(captainMinBst).append('\n');
        sb.append("standardMinBst: ").append(standardMinBst).append('\n');
        sb.append("# Global fallback shiny denominator (per-tier rates are configured in tier_presets.json).\n");
        sb.append("shinyChance: ").append(shinyChance).append('\n');
        sb.append("# Relative roll weights for Iron / Emerald / Sapphire / Amethyst / Apex packs.\n");
        appendDoubleMap(sb, "captainTierWeights", captainTierWeights);
        appendDoubleMap(sb, "standardTierWeights", standardTierWeights);
        sb.append("# Lowercase Pixelmon species forced into Captain eligibility or excluded from all pools.\n");
        appendStringList(sb, "captainWhitelist", captainWhitelist);
        appendStringList(sb, "speciesBlacklist", speciesBlacklist);
        sb.append('\n');

        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# 5. Automated Tournament Scheduler\n");
        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# Enable recurring automatic tournaments managed by TournamentScheduler.\n");
        sb.append("schedulerEnabled: ").append(schedulerEnabled).append('\n');
        sb.append("# Schedule strategy: \"interval\" (every N minutes) or \"fixed_times\" (24h HH:mm clock times).\n");
        sb.append("schedulerMode: ").append(yamlQuote(schedulerMode != null ? schedulerMode : "interval")).append('\n');
        sb.append("# Minutes between triggered tournaments when schedulerMode is \"interval\".\n");
        sb.append("schedulerIntervalMinutes: ").append(schedulerIntervalMinutes).append('\n');
        sb.append("# Timezone ID (e.g. \"UTC\", \"America/New_York\") used for \"fixed_times\" scheduling.\n");
        sb.append("schedulerTimezone: ").append(yamlQuote(schedulerTimezone != null ? schedulerTimezone : "UTC")).append('\n');
        sb.append("# Daily 24h HH:mm times checked when schedulerMode is \"fixed_times\".\n");
        appendStringList(sb, "schedulerFixedTimes", schedulerFixedTimes);
        sb.append("# Ordered cup tiers rotated through on each scheduled trigger (\"low\", \"medium\", \"high\").\n");
        appendStringList(sb, "schedulerCupRotation", schedulerCupRotation);
        sb.append("# Minimum online players required before the scheduler opens a tournament.\n");
        sb.append("schedulerMinOnlinePlayers: ").append(schedulerMinOnlinePlayers).append("\n\n");

        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# 6. Discord Webhook Announcements\n");
        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# Enable non-blocking Discord webhook embeds on countdown open and champion victory.\n");
        sb.append("discordWebhookEnabled: ").append(discordWebhookEnabled).append('\n');
        sb.append("# Target Discord channel webhook URL (leave empty to keep disabled).\n");
        sb.append("discordWebhookUrl: ").append(yamlQuote(discordWebhookUrl != null ? discordWebhookUrl : "")).append('\n');
        sb.append("# Author and footer display name used on webhook messages.\n");
        sb.append("discordServerName: ").append(yamlQuote(discordServerName != null ? discordServerName : "PokeDraft Arena")).append('\n');
        sb.append("# Decimal RGB accent color for Discord embeds (e.g. 16498468 = #FBBF24 gold).\n");
        sb.append("discordEmbedColor: ").append(discordEmbedColor).append('\n');
        sb.append("# Toggle countdown start and champion result webhook posts individually.\n");
        sb.append("discordAnnounceCountdown: ").append(discordAnnounceCountdown).append('\n');
        sb.append("discordAnnounceWinner: ").append(discordAnnounceWinner).append("\n\n");

        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# 7. Cup Rewards, Blocked Commands & Lobby Lore\n");
        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# Console commands run silently for tournament champions (%player% expands to winner name).\n");
        appendRewardsMap(sb, rewards);
        sb.append("# Root commands blocked while a player is locked inside an active tournament.\n");
        appendStringList(sb, "blockedCommands", blockedCommands);
        sb.append("# Custom Lobby lore lines per cup (%amount% expands with your configured currencySymbol).\n");
        appendStringList(sb, "lowTierLore", lowTierLore);
        appendStringList(sb, "mediumTierLore", mediumTierLore);
        appendStringList(sb, "highTierLore", highTierLore);
        sb.append('\n');

        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# 8. Database Storage\n");
        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# JDBC connection string (defaults to embedded SQLite inside config/pokedraft/data/pokedraft.db).\n");
        sb.append("dbUrl: ").append(yamlQuote(dbUrl != null ? dbUrl : ModPaths.defaultSqliteUrl())).append('\n');
        sb.append("# Credentials used only when dbUrl points to an external MySQL database.\n");
        sb.append("dbUser: ").append(yamlQuote(dbUser != null ? dbUser : "root")).append('\n');
        sb.append("dbPass: ").append(yamlQuote(dbPass != null ? dbPass : "password")).append("\n\n");

        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# 9. Arenas\n");
        sb.append("# -----------------------------------------------------------------------------\n");
        sb.append("# Manage in-game with /pokedraft setarena <name> <p1|p2|spec>.\n");
        appendArenasList(sb, arenas);
        return sb.toString();
    }

    private static String yamlQuote(String value) {
        if (value == null) {
            return "\"\"";
        }
        StringBuilder out = new StringBuilder(value.length() + 4);
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '"' -> out.append("\\\"");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> out.append(c);
            }
        }
        out.append('"');
        return out.toString();
    }

    private static String yamlKey(String key) {
        if (key != null && key.matches("[A-Za-z0-9_.-]+")) {
            return key;
        }
        return yamlQuote(key != null ? key : "");
    }

    private static void appendStringList(StringBuilder sb, String key, List<String> values) {
        if (values == null || values.isEmpty()) {
            sb.append(key).append(": []\n");
            return;
        }
        sb.append(key).append(":\n");
        for (String item : values) {
            if (item != null) {
                sb.append("  - ").append(yamlQuote(item)).append('\n');
            }
        }
    }

    private static void appendIntList(StringBuilder sb, String key, List<Integer> values) {
        if (values == null || values.isEmpty()) {
            sb.append(key).append(": []\n");
            return;
        }
        sb.append(key).append(":\n");
        for (Integer item : values) {
            if (item != null) {
                sb.append("  - ").append(item).append('\n');
            }
        }
    }

    private static void appendDoubleMap(StringBuilder sb, String key, Map<String, Double> map) {
        if (map == null || map.isEmpty()) {
            sb.append(key).append(": {}\n");
            return;
        }
        sb.append(key).append(":\n");
        for (Map.Entry<String, Double> entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                sb.append("  ").append(yamlKey(entry.getKey())).append(": ").append(entry.getValue()).append('\n');
            }
        }
    }

    private static void appendTierBstRangesMap(StringBuilder sb, Map<String, int[]> ranges) {
        Map<String, int[]> defaults = createDefaultTierBstRanges();
        sb.append("tierBstRanges:\n");
        for (DraftTier tier : DraftTier.values()) {
            String key = tier.getKey();
            int[] pair = (ranges != null && ranges.containsKey(key)) ? ranges.get(key) : defaults.get(key);
            int min = pair != null && pair.length >= 2 ? pair[0] : 0;
            int max = pair != null && pair.length >= 2 ? pair[1] : 999;
            sb.append("  ").append(yamlKey(key)).append(":\n");
            sb.append("    min: ").append(min).append('\n');
            sb.append("    max: ").append(max).append('\n');
        }
    }

    private static void appendRewardsMap(StringBuilder sb, Map<String, List<String>> rewardMap) {
        if (rewardMap == null || rewardMap.isEmpty()) {
            sb.append("rewards: {}\n");
            return;
        }
        sb.append("rewards:\n");
        for (Map.Entry<String, List<String>> entry : rewardMap.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            List<String> cmds = entry.getValue();
            if (cmds == null || cmds.isEmpty()) {
                sb.append("  ").append(yamlKey(entry.getKey())).append(": []\n");
            } else {
                sb.append("  ").append(yamlKey(entry.getKey())).append(":\n");
                for (String cmd : cmds) {
                    if (cmd != null) {
                        sb.append("    - ").append(yamlQuote(cmd)).append('\n');
                    }
                }
            }
        }
    }

    private static void appendArenasList(StringBuilder sb, List<Arena> arenaList) {
        if (arenaList == null || arenaList.isEmpty()) {
            sb.append("arenas: []\n");
            return;
        }
        sb.append("arenas:\n");
        for (Arena arena : arenaList) {
            sb.append("  - name: ").append(yamlQuote(arena.getName())).append('\n');
            sb.append("    dimension: ").append(yamlQuote(arena.getDimension())).append('\n');
            sb.append("    p1x: ").append(arena.getP1x()).append('\n');
            sb.append("    p1y: ").append(arena.getP1y()).append('\n');
            sb.append("    p1z: ").append(arena.getP1z()).append('\n');
            sb.append("    p2x: ").append(arena.getP2x()).append('\n');
            sb.append("    p2y: ").append(arena.getP2y()).append('\n');
            sb.append("    p2z: ").append(arena.getP2z()).append('\n');
            if (arena.hasSpec()) {
                sb.append("    hasSpec: true\n");
                sb.append("    specX: ").append(arena.getSpecX()).append('\n');
                sb.append("    specY: ").append(arena.getSpecY()).append('\n');
                sb.append("    specZ: ").append(arena.getSpecZ()).append('\n');
            }
        }
    }

    public static String formatCurrency(int amount) {
        return formatCurrency((long) amount);
    }

    public static String formatCurrency(long amount) {
        String sym = currencySymbol != null ? currencySymbol : "$";
        String formatted = NumberFormat.getIntegerInstance(Locale.US).format(Math.abs(amount));
        return amount < 0 ? "-" + sym + formatted : sym + formatted;
    }

    public static List<String> getTierLore(String tier) {
        if ("medium".equalsIgnoreCase(tier)) return mediumTierLore;
        if ("high".equalsIgnoreCase(tier)) return highTierLore;
        return lowTierLore;
    }

    public static int getRequiredPlayers(String tier) {
        if (tier.equalsIgnoreCase("medium")) return mediumPlayersRequired;
        if (tier.equalsIgnoreCase("high")) return highPlayersRequired;
        return lowPlayersRequired;
    }

    public static String normalizeDraftPoolMode(String value) {
        if (value == null) {
            return "hybrid";
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if ("custom_only".equals(normalized) || "default_only".equals(normalized) || "hybrid".equals(normalized)) {
            return normalized;
        }
        return "hybrid";
    }

    public static String cycleDraftPoolMode() {
        String current = normalizeDraftPoolMode(draftPoolMode);
        if ("hybrid".equals(current)) {
            draftPoolMode = "custom_only";
        } else if ("custom_only".equals(current)) {
            draftPoolMode = "default_only";
        } else {
            draftPoolMode = "hybrid";
        }
        return draftPoolMode;
    }

    public static String formatDraftPoolModeLabel(String mode) {
        String normalized = normalizeDraftPoolMode(mode);
        if ("custom_only".equals(normalized)) {
            return "CUSTOM ONLY";
        }
        if ("default_only".equals(normalized)) {
            return "DEFAULT ONLY";
        }
        return "HYBRID";
    }

    public static Map<String, int[]> createDefaultTierBstRanges() {
        Map<String, int[]> map = new LinkedHashMap<>();
        map.put(DraftTier.IRON.getKey(), new int[]{420, 485});
        map.put(DraftTier.EMERALD.getKey(), new int[]{485, 525});
        map.put(DraftTier.SAPPHIRE.getKey(), new int[]{525, 565});
        map.put(DraftTier.AMETHYST.getKey(), new int[]{565, 600});
        map.put(DraftTier.APEX.getKey(), new int[]{600, 999});
        return map;
    }

    private static Map<String, Object> createDefaultTierBstYamlMap() {
        Map<String, Object> root = new LinkedHashMap<>();
        for (Map.Entry<String, int[]> entry : createDefaultTierBstRanges().entrySet()) {
            Map<String, Object> pair = new LinkedHashMap<>();
            pair.put("min", entry.getValue()[0]);
            pair.put("max", entry.getValue()[1]);
            root.put(entry.getKey(), pair);
        }
        return root;
    }

    private static Map<String, int[]> parseTierBstRanges(Object raw) {
        Map<String, int[]> result = createDefaultTierBstRanges();
        if (raw instanceof Map<?, ?> rawMap) {
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                if (entry.getKey() == null) {
                    continue;
                }
                String key = entry.getKey().toString().trim().toLowerCase(Locale.ROOT);
                int[] fallback = result.getOrDefault(key, new int[]{0, 999});
                int min = fallback[0];
                int max = fallback[1];
                if (entry.getValue() instanceof Map<?, ?> pairMap) {
                    Object minObj = pairMap.get("min");
                    Object maxObj = pairMap.get("max");
                    if (minObj instanceof Number nMin) {
                        min = nMin.intValue();
                    }
                    if (maxObj instanceof Number nMax) {
                        max = nMax.intValue();
                    }
                } else if (entry.getValue() instanceof List<?> pairList && pairList.size() >= 2) {
                    if (pairList.get(0) instanceof Number nMin) {
                        min = nMin.intValue();
                    }
                    if (pairList.get(1) instanceof Number nMax) {
                        max = nMax.intValue();
                    }
                }
                min = Math.max(0, Math.min(999, min));
                max = Math.max(min, Math.min(999, max));
                result.put(key, new int[]{min, max});
            }
        }
        return result;
    }

    public static int[] getTierBstRange(DraftTier tier) {
        Map<String, int[]> defaults = createDefaultTierBstRanges();
        String key = tier != null ? tier.getKey() : DraftTier.IRON.getKey();
        int[] range = (tierBstRanges != null && tierBstRanges.containsKey(key))
                ? tierBstRanges.get(key)
                : defaults.getOrDefault(key, new int[]{0, 999});
        if (range == null || range.length < 2) {
            return new int[]{0, 999};
        }
        int min = Math.max(0, range[0]);
        int max = Math.max(min, range[1]);
        return new int[]{min, max};
    }

    public static boolean isWithinTierBstRange(DraftTier tier, int bst) {
        if (bst <= 0 || tier == null) {
            return true;
        }
        int[] range = getTierBstRange(tier);
        return bst >= range[0] && bst <= range[1];
    }

    public static String formatTierBstRange(DraftTier tier) {
        int[] range = getTierBstRange(tier);
        return range[0] + " - " + range[1];
    }
}
