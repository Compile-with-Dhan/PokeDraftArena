package com.rarecandy.pokedraft.config;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ShowdownSetParser {

    private static final Pattern GENDER_SUFFIX = Pattern.compile("\\s*\\((M|F)\\)\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern STAT_PAIR = Pattern.compile("(\\d+)\\s+(HP|Atk|Def|SpA|SpD|Spe)", Pattern.CASE_INSENSITIVE);

    private static final Map<String, String> FORM_SUFFIX_MAP = createFormSuffixMap();

    private ShowdownSetParser() {
    }

    private static Map<String, String> createFormSuffixMap() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("mega-x", "megax");
        map.put("mega-y", "megay");
        map.put("mega", "mega");
        map.put("alola", "alolan");
        map.put("alolan", "alolan");
        map.put("galar", "galarian");
        map.put("galarian", "galarian");
        map.put("hisui", "hisuian");
        map.put("hisuian", "hisuian");
        map.put("paldea", "paldean");
        map.put("paldean", "paldean");
        map.put("therian", "therian");
        map.put("incarnate", "incarnate");
        map.put("origin", "origin");
        map.put("sky", "sky");
        map.put("wash", "wash");
        map.put("heat", "heat");
        map.put("frost", "frost");
        map.put("fan", "fan");
        map.put("mow", "mow");
        map.put("black", "black");
        map.put("white", "white");
        map.put("primal", "primal");
        map.put("unbound", "unbound");
        map.put("complete", "complete");
        map.put("crowned", "crowned");
        map.put("crowned-sword", "crowned");
        map.put("crowned-shield", "crowned");
        map.put("dusk-mane", "duskmane");
        map.put("dawn-wings", "dawnwings");
        map.put("rapid-strike", "rapidstrike");
        map.put("single-strike", "singlestrike");
        map.put("bloodmoon", "bloodmoon");
        map.put("wellspring", "wellspring");
        map.put("hearthflame", "hearthflame");
        map.put("cornerstone", "cornerstone");
        map.put("midnight", "midnight");
        map.put("dusk", "dusk");
        map.put("blade", "blade");
        map.put("east", "east");
        map.put("sandy", "sandy");
        map.put("trash", "trash");
        map.put("attack", "attack");
        map.put("defense", "defense");
        map.put("speed", "speed");
        map.put("zen", "zen");
        map.put("ash", "ash");
        map.put("low-key", "lowkey");
        map.put("ice", "ice");
        map.put("shadow", "shadow");
        return map;
    }

    public static List<LoadoutRepository.LoadoutEntry> parseSets(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return List.of();
        }

        String normalized = rawText.replace("\r\n", "\n").replace('\r', '\n');
        String[] blocks = normalized.split("\\n\\s*\\n+");
        List<LoadoutRepository.LoadoutEntry> entries = new ArrayList<>();

        for (String block : blocks) {
            LoadoutRepository.LoadoutEntry entry = parseSingleBlock(block);
            if (entry != null) {
                entries.add(entry);
            }
        }
        return entries;
    }

    private static LoadoutRepository.LoadoutEntry parseSingleBlock(String block) {
        if (block == null || block.trim().isEmpty()) {
            return null;
        }
        List<String> lines = new ArrayList<>();
        for (String line : block.split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }
        if (lines.isEmpty()) {
            return null;
        }

        LoadoutRepository.LoadoutEntry entry = new LoadoutRepository.LoadoutEntry();
        entry.ivs = defaultIvs();
        entry.evs = defaultEvs();
        entry.moves = new ArrayList<>();
        entry.weight = 1.0;

        String header = lines.get(0);
        String leftPart = header;
        int atIdx = header.lastIndexOf('@');
        if (atIdx >= 0) {
            leftPart = header.substring(0, atIdx).trim();
            String itemRaw = header.substring(atIdx + 1).trim();
            entry.heldItem = normalizeHeldItemId(itemRaw);
        } else {
            entry.heldItem = "";
        }

        leftPart = GENDER_SUFFIX.matcher(leftPart).replaceFirst("").trim();
        String speciesRaw = extractSpeciesFromNickname(leftPart);
        if (speciesRaw.isEmpty()) {
            return null;
        }

        splitSpeciesAndForm(speciesRaw, entry);
        if (entry.species.isEmpty()) {
            return null;
        }

        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.startsWith("ability:")) {
                entry.ability = line.substring("ability:".length()).trim();
            } else if (lower.startsWith("shiny:")) {
                String val = line.substring("shiny:".length()).trim().toLowerCase(Locale.ROOT);
                entry.shiny = val.equals("yes") || val.equals("true");
            } else if (lower.startsWith("evs:")) {
                parseStatLine(line.substring("evs:".length()), entry.evs, 252);
            } else if (lower.startsWith("ivs:")) {
                parseStatLine(line.substring("ivs:".length()), entry.ivs, 31);
            } else if (lower.endsWith(" nature")) {
                String nat = line.substring(0, line.length() - " nature".length()).trim();
                if (!nat.isEmpty()) {
                    entry.nature = nat.substring(0, 1).toUpperCase(Locale.ROOT) + nat.substring(1).toLowerCase(Locale.ROOT);
                }
            } else if (line.startsWith("-")) {
                if (entry.moves.size() < 4) {
                    String move = line.substring(1).trim();
                    if (!move.isEmpty()) {
                        entry.moves.add(move);
                    }
                }
            }
        }

        entry.normalize(entry.species);
        return entry;
    }

    private static String extractSpeciesFromNickname(String rawLeft) {
        if (rawLeft == null) {
            return "";
        }
        String trimmed = rawLeft.trim();
        int closeIdx = trimmed.lastIndexOf(')');
        if (closeIdx == trimmed.length() - 1 && closeIdx > 0) {
            int openIdx = trimmed.lastIndexOf('(', closeIdx);
            if (openIdx >= 0) {
                return trimmed.substring(openIdx + 1, closeIdx).trim();
            }
        }
        return trimmed;
    }

    private static void splitSpeciesAndForm(String rawSpecies, LoadoutRepository.LoadoutEntry entry) {
        String lower = rawSpecies.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> suffix : FORM_SUFFIX_MAP.entrySet()) {
            String dashed = "-" + suffix.getKey();
            if (lower.endsWith(dashed) && rawSpecies.length() > dashed.length()) {
                entry.species = rawSpecies.substring(0, rawSpecies.length() - dashed.length()).trim();
                entry.form = suffix.getValue();
                return;
            }
        }
        entry.species = rawSpecies;
        entry.form = "";
    }

    private static void parseStatLine(String rawStats, Map<String, Integer> target, int maxValue) {
        Matcher matcher = STAT_PAIR.matcher(rawStats);
        while (matcher.find()) {
            try {
                int val = Math.max(0, Math.min(maxValue, Integer.parseInt(matcher.group(1))));
                String statKey = normalizeStatKey(matcher.group(2));
                if (statKey != null) {
                    target.put(statKey, val);
                }
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private static String normalizeStatKey(String token) {
        if (token == null) {
            return null;
        }
        return switch (token.toLowerCase(Locale.ROOT)) {
            case "hp" -> "hp";
            case "atk" -> "attack";
            case "def" -> "defense";
            case "spa" -> "spatk";
            case "spd" -> "spdef";
            case "spe" -> "speed";
            default -> null;
        };
    }

    public static String normalizeHeldItemId(String rawItemName) {
        if (rawItemName == null || rawItemName.trim().isEmpty()) {
            return "";
        }
        String trimmed = rawItemName.trim();
        boolean pixelmonRegistryLoaded = isPixelmonItemRegistryLoaded();

        if (trimmed.contains(":")) {
            ResourceLocation parsed = ResourceLocation.tryParse(trimmed.toLowerCase(Locale.ROOT));
            if (parsed == null) {
                return "";
            }
            if (!pixelmonRegistryLoaded || isItemRegistered(parsed)) {
                return parsed.toString();
            }
            return "";
        }

        String snake = trimmed.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (snake.isEmpty()) {
            return "";
        }

        ResourceLocation pixelmonLoc = ResourceLocation.fromNamespaceAndPath("pixelmon", snake);
        if (!pixelmonRegistryLoaded) {
            return pixelmonLoc.toString();
        }
        if (isItemRegistered(pixelmonLoc)) {
            return pixelmonLoc.toString();
        }
        ResourceLocation mcLoc = ResourceLocation.fromNamespaceAndPath("minecraft", snake);
        if (isItemRegistered(mcLoc)) {
            return mcLoc.toString();
        }
        return "";
    }

    private static boolean isPixelmonItemRegistryLoaded() {
        try {
            for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
                if ("pixelmon".equals(id.getNamespace())) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isItemRegistered(ResourceLocation id) {
        try {
            Item item = BuiltInRegistries.ITEM.get(id);
            return item != null && item != Items.AIR;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static Map<String, Integer> defaultIvs() {
        Map<String, Integer> ivs = new LinkedHashMap<>();
        ivs.put("hp", 31);
        ivs.put("attack", 31);
        ivs.put("defense", 31);
        ivs.put("spatk", 31);
        ivs.put("spdef", 31);
        ivs.put("speed", 31);
        return ivs;
    }

    public static Map<String, Integer> defaultEvs() {
        Map<String, Integer> evs = new LinkedHashMap<>();
        evs.put("hp", 0);
        evs.put("attack", 0);
        evs.put("defense", 0);
        evs.put("spatk", 0);
        evs.put("spdef", 0);
        evs.put("speed", 0);
        return evs;
    }
}
