package com.rarecandy.rtourna.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.rarecandy.rtourna.model.Arena;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ConfigManager {
    public static int lowPlayersRequired = 2;
    public static int mediumPlayersRequired = 2;
    public static int highPlayersRequired = 2;

    public static int lowBet = 1000;
    public static int mediumBet = 5000;
    public static int highBet = 10000;

    public static double firstPlaceCut = 60.0;
    public static double secondPlaceCut = 30.0;
    public static double thirdPlaceCut = 10.0;

    public static int shinyChance = 4096;
    public static boolean sendRestoreMessage = true;
    public static String dbUrl = "jdbc:mysql://localhost:3306/rtourna";
    public static String dbUser = "root";
    public static String dbPass = "password";

    public static List<String> lowTierLore = new ArrayList<>();
    public static List<String> mediumTierLore = new ArrayList<>();
    public static List<String> highTierLore = new ArrayList<>();

    public static List<Arena> arenas = new ArrayList<>();
    public static Map<String, List<String>> rewards = new HashMap<>();

    public static Map<String, Map<String, PokemonLoadout>> tierLoadouts = new HashMap<>();

    public static class PokemonLoadout {
        public List<String> moves = new ArrayList<>();
        public String ability = "";
        public String nature = "";
        public String heldItem = "";
        public Map<String, Integer> ivs = new HashMap<>();
        public Map<String, Integer> evs = new HashMap<>();
    }

    public static void loadConfig(File modFolder) {
        if (!modFolder.exists()) {
            modFolder.mkdirs();
        }

        File loadoutsDir = new File(modFolder, "loadouts");
        if (!loadoutsDir.exists()) {
            loadoutsDir.mkdirs();
        }

        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        String[] tiers = {"common", "uncommon", "rare", "epic", "legendary", "mythic"};
        tierLoadouts.clear();

        for (String tier : tiers) {
            File tierFile = new File(loadoutsDir, tier + ".json");
            if (!tierFile.exists()) {
                try {
                    tierFile.createNewFile();
                    Map<String, PokemonLoadout> sample = new HashMap<>();
                    PokemonLoadout l = new PokemonLoadout();
                    l.moves = List.of("Earthquake", "Outrage", "Swords Dance", "Stone Edge");
                    l.ability = "Rough Skin";
                    l.nature = "Jolly";
                    l.heldItem = "pixelmon:life_orb";
                    l.ivs = Map.of("hp", 31, "attack", 31, "defense", 31, "spatk", 31, "spdef", 31, "speed", 31);
                    l.evs = Map.of("attack", 252, "speed", 252, "hp", 4);
                    sample.put("Garchomp", l);

                    FileWriter writer = new FileWriter(tierFile);
                    gson.toJson(sample, writer);
                    writer.close();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }

            try {
                Type type = new TypeToken<Map<String, PokemonLoadout>>(){}.getType();
                Map<String, PokemonLoadout> loaded = gson.fromJson(new FileReader(tierFile), type);
                tierLoadouts.put(tier, loaded != null ? loaded : new HashMap<>());
            } catch (Exception e) {
                e.printStackTrace();
                tierLoadouts.put(tier, new HashMap<>());
            }
        }

        File configFile = new File(modFolder, "rtourna.yml");
        Yaml yaml = new Yaml();

        if (!configFile.exists()) {
            try {
                configFile.createNewFile();
                Map<String, Object> data = new HashMap<>();
                data.put("lowPlayersRequired", 2);
                data.put("mediumPlayersRequired", 2);
                data.put("highPlayersRequired", 2);

                data.put("lowBet", 1000);
                data.put("mediumBet", 5000);
                data.put("highBet", 10000);

                data.put("firstPlaceCut", 60.0);
                data.put("secondPlaceCut", 30.0);
                data.put("thirdPlaceCut", 10.0);

                data.put("shinyChance", 4096);
                data.put("sendRestoreMessage", true);
                data.put("dbUrl", "jdbc:mysql://localhost:3306/rtourna");
                data.put("dbUser", "root");
                data.put("dbPass", "password");

                data.put("lowTierLore", List.of("§7Entry Fee: §a$%amount%", "§7A casual raffle tournament for beginners.", "§7Spin 6 randomized Pokémon & battle!", "", "§eClick to pay entry fee and enter queue!"));
                data.put("mediumTierLore", List.of("§7Entry Fee: §6$%amount%", "§7Higher stakes, better overall rewards.", "§7Test your raffle luck against seasoned trainers!", "", "§eClick to pay entry fee and enter queue!"));
                data.put("highTierLore", List.of("§7Entry Fee: §c$%amount%", "§7High stakes tournament for ultimate glory.", "§7Massive rewards and top-tier bragging rights!", "", "§eClick to pay entry fee and enter queue!"));

                Map<String, Object> arena1 = new HashMap<>();
                arena1.put("name", "Arena 1");
                arena1.put("dimension", "minecraft:overworld");
                arena1.put("p1x", 100.5); arena1.put("p1y", 70.0); arena1.put("p1z", 100.5);
                arena1.put("p2x", 120.5); arena1.put("p2y", 70.0); arena1.put("p2z", 100.5);
                data.put("arenas", List.of(arena1));

                Map<String, List<String>> defRewards = new HashMap<>();
                defRewards.put("low", List.of("give %player% rare_candy 1"));
                defRewards.put("medium", List.of("give %player% rare_candy 3"));
                defRewards.put("high", List.of("give %player% diamond 5", "give %player% master_ball 1"));
                data.put("rewards", defRewards);

                FileWriter writer = new FileWriter(configFile);
                yaml.dump(data, writer);
                writer.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        try {
            InputStream inputStream = new FileInputStream(configFile);
            Map<String, Object> data = yaml.load(inputStream);
            if (data != null) {
                lowPlayersRequired = (int) data.getOrDefault("lowPlayersRequired", 2);
                mediumPlayersRequired = (int) data.getOrDefault("mediumPlayersRequired", 2);
                highPlayersRequired = (int) data.getOrDefault("highPlayersRequired", 2);

                lowBet = (int) data.getOrDefault("lowBet", 1000);
                mediumBet = (int) data.getOrDefault("mediumBet", 5000);
                highBet = (int) data.getOrDefault("highBet", 10000);

                firstPlaceCut = ((Number) data.getOrDefault("firstPlaceCut", 60.0)).doubleValue();
                secondPlaceCut = ((Number) data.getOrDefault("secondPlaceCut", 30.0)).doubleValue();
                thirdPlaceCut = ((Number) data.getOrDefault("thirdPlaceCut", 10.0)).doubleValue();

                shinyChance = (int) data.getOrDefault("shinyChance", 4096);

                if (data.containsKey("sendRestoreMessage")) {
                    sendRestoreMessage = (boolean) data.get("sendRestoreMessage");
                }

                if (data.containsKey("lowTierLore")) lowTierLore = (List<String>) data.get("lowTierLore");
                if (data.containsKey("mediumTierLore")) mediumTierLore = (List<String>) data.get("mediumTierLore");
                if (data.containsKey("highTierLore")) highTierLore = (List<String>) data.get("highTierLore");

                dbUrl = (String) data.getOrDefault("dbUrl", "jdbc:mysql://localhost:3306/rtourna");
                dbUser = (String) data.getOrDefault("dbUser", "root");
                dbPass = (String) data.getOrDefault("dbPass", "password");

                arenas.clear();
                if (data.containsKey("arenas")) {
                    List<Map<String, Object>> arenaList = (List<Map<String, Object>>) data.get("arenas");
                    for (Map<String, Object> a : arenaList) {
                        arenas.add(new Arena(
                                (String) a.get("name"),
                                (String) a.get("dimension"),
                                ((Number) a.get("p1x")).doubleValue(), ((Number) a.get("p1y")).doubleValue(), ((Number) a.get("p1z")).doubleValue(),
                                ((Number) a.get("p2x")).doubleValue(), ((Number) a.get("p2y")).doubleValue(), ((Number) a.get("p2z")).doubleValue()
                        ));
                    }
                }

                if (data.containsKey("rewards")) {
                    rewards = (Map<String, List<String>>) data.get("rewards");
                }
            }
            inputStream.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void saveConfig(File modFolder) {
        File configFile = new File(modFolder, "rtourna.yml");
        Yaml yaml = new Yaml();
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("lowPlayersRequired", lowPlayersRequired);
            data.put("mediumPlayersRequired", mediumPlayersRequired);
            data.put("highPlayersRequired", highPlayersRequired);

            data.put("lowBet", lowBet);
            data.put("mediumBet", mediumBet);
            data.put("highBet", highBet);

            data.put("firstPlaceCut", firstPlaceCut);
            data.put("secondPlaceCut", secondPlaceCut);
            data.put("thirdPlaceCut", thirdPlaceCut);

            data.put("shinyChance", shinyChance);
            data.put("sendRestoreMessage", sendRestoreMessage);
            data.put("dbUrl", dbUrl);
            data.put("dbUser", dbUser);
            data.put("dbPass", dbPass);
            data.put("lowTierLore", lowTierLore);
            data.put("mediumTierLore", mediumTierLore);
            data.put("highTierLore", highTierLore);

            List<Map<String, Object>> arenaList = new ArrayList<>();
            for (Arena arena : arenas) {
                Map<String, Object> aMap = new HashMap<>();
                aMap.put("name", arena.getName());
                aMap.put("dimension", arena.getDimension());
                aMap.put("p1x", arena.getP1x());
                aMap.put("p1y", arena.getP1y());
                aMap.put("p1z", arena.getP1z());
                aMap.put("p2x", arena.getP2x());
                aMap.put("p2y", arena.getP2y());
                aMap.put("p2z", arena.getP2z());
                arenaList.add(aMap);
            }
            data.put("arenas", arenaList);
            data.put("rewards", rewards);

            FileWriter writer = new FileWriter(configFile);
            yaml.dump(data, writer);
            writer.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static int getRequiredPlayers(String tier) {
        if (tier.equalsIgnoreCase("medium")) return mediumPlayersRequired;
        if (tier.equalsIgnoreCase("high")) return highPlayersRequired;
        return lowPlayersRequired;
    }
}