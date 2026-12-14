package com.rarecandy.pokedraft;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.rarecandy.pokedraft.compat.EconomyBridge;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.LoadoutRepository;
import com.rarecandy.pokedraft.config.ShowdownSetParser;
import com.rarecandy.pokedraft.db.DatabaseManager;
import com.rarecandy.pokedraft.gui.studio.StudioBstRangesMenu;
import com.rarecandy.pokedraft.gui.studio.StudioHubMenu;
import com.rarecandy.pokedraft.gui.studio.StudioNaturePickerMenu;
import com.rarecandy.pokedraft.gui.studio.StudioSetInspectorMenu;
import com.rarecandy.pokedraft.draft.ChemistryEngine;
import com.rarecandy.pokedraft.draft.ChemistryImpact;
import com.rarecandy.pokedraft.draft.DraftEngine;
import com.rarecandy.pokedraft.draft.DraftOption;
import com.rarecandy.pokedraft.draft.DraftPoolManager;
import com.rarecandy.pokedraft.draft.DraftSession;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.draft.DraftedSlot;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.LobbyMenu;
import com.rarecandy.pokedraft.match.BracketManager;
import com.rarecandy.pokedraft.model.Arena;
import com.rarecandy.pokedraft.model.PlayerData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.Yaml;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class Phase3VerificationTest {

    @Test
    void economyBridgeFallsBackCleanlyWithoutBukkit() {
        String prevProvider = ConfigManager.economyProvider;
        try {
            ConfigManager.economyProvider = "auto";
            EconomyBridge.init();
            assertEquals("Pixelmon BankAccount", EconomyBridge.getActiveProviderLabel());

            ConfigManager.economyProvider = "essentials";
            EconomyBridge.init();
            assertEquals("Pixelmon BankAccount", EconomyBridge.getActiveProviderLabel());
        } finally {
            ConfigManager.economyProvider = prevProvider;
        }
    }

    @Test
    void currencyFormatterUsesConfiguredSymbolAndGrouping() {
        String prevSymbol = ConfigManager.currencySymbol;
        try {
            ConfigManager.currencySymbol = "$";
            assertEquals("$25,000", ConfigManager.formatCurrency(25000L));
            ConfigManager.currencySymbol = "₹";
            assertEquals("₹25,000", ConfigManager.formatCurrency(25000));
            assertEquals("-₹500", ConfigManager.formatCurrency(-500));
        } finally {
            ConfigManager.currencySymbol = prevSymbol;
        }
    }

    @Test
    void chemistryTierUpAndPayoutMathAreExact() {
        assertEquals(DraftTier.IRON, DraftTier.IRON.upgradeBy(0));
        assertEquals(DraftTier.SAPPHIRE, DraftTier.IRON.upgradeBy(2));
        assertEquals(DraftTier.APEX, DraftTier.EMERALD.upgradeBy(10));

        DraftSession session = new DraftSession(UUID.randomUUID(), 2400);
        session.getRoster()[0] = new DraftedSlot(
                0,
                true,
                null,
                DraftTier.IRON,
                DraftTier.IRON,
                0,
                List.of(),
                List.of("dragon", "ground"),
                4,
                null
        );
        ChemistryEngine.recalculateRoster(session, null);
        assertEquals(DraftTier.IRON, session.getRoster()[0].getEffectiveTier());

        DraftOption ally = new DraftOption(null, "Salamence", DraftTier.IRON, List.of("dragon", "flying"), 4, null);
        ChemistryImpact impact = ChemistryEngine.simulatePick(session, ally);
        assertEquals(DraftTier.SAPPHIRE, impact.getCandidateEffectiveTier());
        assertEquals(DraftTier.SAPPHIRE, impact.getTeammateUpgrades().get(0));

        double prev1 = ConfigManager.firstPlaceCut;
        double prev2 = ConfigManager.secondPlaceCut;
        double prev3 = ConfigManager.thirdPlaceCut;
        double prevHouse = ConfigManager.houseCutPercent;
        try {
            ConfigManager.firstPlaceCut = 60.0;
            ConfigManager.secondPlaceCut = 30.0;
            ConfigManager.thirdPlaceCut = 10.0;
            ConfigManager.houseCutPercent = 0.0;

            BracketManager.PodiumPayout p1 = BracketManager.calculatePodiumPayouts(1000, 1, false, 0);
            assertEquals(0, p1.houseFee());
            assertEquals(1000, p1.firstAmount());

            BracketManager.PodiumPayout p2 = BracketManager.calculatePodiumPayouts(2000, 2, true, 0);
            assertEquals(2000, p2.firstAmount() + p2.secondAmount());
            assertEquals(666, p2.secondAmount());
            assertEquals(1334, p2.firstAmount());

            BracketManager.PodiumPayout p3 = BracketManager.calculatePodiumPayouts(3000, 3, true, 1);
            assertEquals(3000, p3.firstAmount() + p3.secondAmount() + p3.thirdPaidTotal());
            assertEquals(1800, p3.firstAmount());
            assertEquals(900, p3.secondAmount());
            assertEquals(300, p3.perThirdAmount());

            BracketManager.PodiumPayout p4 = BracketManager.calculatePodiumPayouts(4000, 4, true, 2);
            assertEquals(4000, p4.firstAmount() + p4.secondAmount() + p4.thirdPaidTotal());
            assertEquals(200, p4.perThirdAmount());

            ConfigManager.houseCutPercent = 10.0;
            BracketManager.PodiumPayout singleNoRake = BracketManager.calculatePodiumPayouts(1000, 1, false, 0);
            assertEquals(0, singleNoRake.houseFee());
            assertEquals(1000, singleNoRake.firstAmount());

            BracketManager.PodiumPayout raked = BracketManager.calculatePodiumPayouts(10000, 4, true, 2);
            assertEquals(1000, raked.houseFee());
            assertEquals(9000, raked.distributablePot());
            assertEquals(9000, raked.firstAmount() + raked.secondAmount() + raked.thirdPaidTotal());
            assertEquals(10000, raked.houseFee() + raked.firstAmount() + raked.secondAmount() + raked.thirdPaidTotal());
        } finally {
            ConfigManager.firstPlaceCut = prev1;
            ConfigManager.secondPlaceCut = prev2;
            ConfigManager.thirdPlaceCut = prev3;
            ConfigManager.houseCutPercent = prevHouse;
        }
    }

    @Test
    void nonDestructiveAutoMergePreservesUserValuesAndBacksUpBrokenConfigs(@TempDir Path tempDir) throws Exception {
        String partialYaml = ""
                + "lowBet: 7777\n"
                + "currencySymbol: '€'\n"
                + "arenas:\n"
                + "  - name: LegacyStadium\n"
                + "    dimension: minecraft:overworld\n"
                + "    p1x: 42.5\n"
                + "    p1y: 80.0\n"
                + "    p1z: -15.5\n"
                + "    p2x: 62.5\n"
                + "    p2y: 80.0\n"
                + "    p2z: -15.5\n"
                + "rewards:\n"
                + "  low:\n"
                + "    - minecraft:give %player% minecraft:emerald 2\n"
                + "captainTierWeights:\n"
                + "  iron: 0.25\n";
        Path yamlPath = tempDir.resolve("pokedraft.yml");
        Files.writeString(yamlPath, partialYaml, StandardCharsets.UTF_8);

        String partialTheme = ""
                + "{\n"
                + "  \"useResourcePack\": true,\n"
                + "  \"packOpeningTicks\": 60,\n"
                + "  \"legacyNamespace\": \"rtourna:gui\",\n"
                + "  \"lobby\": {\n"
                + "    \"vanillaTitle\": \"Custom Lobby\",\n"
                + "    \"resourcePackTitle\": \"\\uF808\\uE001\"\n"
                + "  }\n"
                + "}\n";
        Path themePath = tempDir.resolve("gui_theme.json");
        Files.writeString(themePath, partialTheme, StandardCharsets.UTF_8);

        try {
            ConfigManager.loadFromDirectory(tempDir);

            assertEquals(7777, ConfigManager.lowBet);
            assertEquals("€", ConfigManager.currencySymbol);
            assertEquals(1, ConfigManager.arenas.size());
            assertEquals("LegacyStadium", ConfigManager.arenas.get(0).getName());
            assertEquals(42.5, ConfigManager.arenas.get(0).getP1x());
            assertEquals(0.0, ConfigManager.houseCutPercent);
            assertEquals(120, ConfigManager.schedulerIntervalMinutes);
            assertEquals(1, ConfigManager.rewards.size());
            assertTrue(ConfigManager.rewards.containsKey("low"));
            assertFalse(ConfigManager.rewards.containsKey("high"));
            assertEquals(0.25, ConfigManager.captainTierWeights.get("iron"));
            assertEquals(0.15, ConfigManager.captainTierWeights.get("apex"));

            String upgradedYamlText = Files.readString(yamlPath, StandardCharsets.UTF_8);
            assertTrue(upgradedYamlText.contains("# 1. Economy & Prize Pool"));
            @SuppressWarnings("unchecked")
            Map<String, Object> mergedYamlDisk = new Yaml().load(upgradedYamlText);
            assertTrue(mergedYamlDisk.containsKey("houseCutPercent"));
            assertTrue(mergedYamlDisk.containsKey("schedulerEnabled"));
            assertTrue(mergedYamlDisk.containsKey("discordWebhookEnabled"));
            assertTrue(mergedYamlDisk.containsKey("allowSameIpJoin"));
            assertEquals(7777, ((Number) mergedYamlDisk.get("lowBet")).intValue());

            assertTrue(ConfigManager.guiTheme.useResourcePack);
            assertEquals(60, ConfigManager.guiTheme.packOpeningTicks);
            assertEquals("Custom Lobby", ConfigManager.guiTheme.lobby.vanillaTitle);
            assertEquals("\uF830\uE001", ConfigManager.guiTheme.lobby.resourcePackTitle);

            JsonObject mergedThemeDisk = JsonParser.parseString(Files.readString(themePath, StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(mergedThemeDisk.get("useResourcePack").getAsBoolean());
            assertEquals(60, mergedThemeDisk.get("packOpeningTicks").getAsInt());
            assertEquals("pokedraft:gui", mergedThemeDisk.get("legacyNamespace").getAsString());
            assertTrue(mergedThemeDisk.has("draftBoard"));
            assertTrue(mergedThemeDisk.has("boosterPack"));

            Path brokenDir = tempDir.resolve("broken_case");
            Files.createDirectories(brokenDir);
            Path brokenYamlPath = brokenDir.resolve("pokedraft.yml");
            String invalidYamlContent = "arenas: [unclosed\n";
            Files.writeString(brokenYamlPath, invalidYamlContent, StandardCharsets.UTF_8);

            ConfigManager.loadFromDirectory(brokenDir);

            assertEquals(invalidYamlContent, Files.readString(brokenYamlPath, StandardCharsets.UTF_8));
            assertTrue(Files.list(brokenDir).anyMatch(p -> p.getFileName().toString().startsWith("pokedraft.yml.broken-")));
        } finally {
            ConfigManager.lowBet = 1000;
            ConfigManager.currencySymbol = "$";
            ConfigManager.houseCutPercent = 0.0;
            ConfigManager.guiTheme = GuiThemeConfig.createDefault();
        }
    }

    @Test
    void organizedYamlRoundTripsWithCommentsAndSpecialLore(@TempDir Path tempDir) throws Exception {
        String prevCurrency = ConfigManager.currencySymbol;
        List<String> prevLowLore = ConfigManager.lowTierLore;
        List<Arena> prevArenas = List.copyOf(ConfigManager.arenas);
        try {
            ConfigManager.loadFromDirectory(tempDir);
            Path freshYaml = tempDir.resolve("pokedraft.yml");
            String generatedText = Files.readString(freshYaml, StandardCharsets.UTF_8);

            assertTrue(generatedText.contains("# 1. Economy & Prize Pool"));
            assertTrue(generatedText.contains("# 2. Queue, Lobby & Anti-Alt Protection"));
            assertTrue(generatedText.contains("# 3. Draft, Team Preview & Battle Timers"));
            assertTrue(generatedText.contains("# 4. Draft Pool, Tiers & Shiny Odds"));
            assertTrue(generatedText.contains("# 5. Automated Tournament Scheduler"));
            assertTrue(generatedText.contains("# 6. Discord Webhook Announcements"));
            assertTrue(generatedText.contains("# 7. Cup Rewards, Blocked Commands & Lobby Lore"));
            assertTrue(generatedText.contains("# 8. Database Storage"));
            assertTrue(generatedText.contains("# 9. Arenas"));
            assertTrue(generatedText.contains("# Backend plugin to handle entry fees and payouts:"));
            assertTrue(generatedText.contains("captainWhitelist: []"));
            assertTrue(generatedText.contains("speciesBlacklist: []"));

            ConfigManager.currencySymbol = "₹";
            ConfigManager.lowTierLore = List.of(
                    "§7Entry Fee: §a$%amount%",
                    "§eNotes: \"Special\" %amount% & colons: 100%"
            );
            ConfigManager.arenas.clear();
            ConfigManager.arenas.add(new Arena(
                    "Grand Stadium: East",
                    "minecraft:the_nether",
                    10.5, 64.0, -20.5,
                    30.5, 64.0, -20.5,
                    true, 20.5, 72.0, -35.5
            ));

            ConfigManager.saveToPath(freshYaml);
            ConfigManager.loadFromDirectory(tempDir);

            assertEquals("₹", ConfigManager.currencySymbol);
            assertEquals("§7Entry Fee: §a₹2,500", LobbyMenu.formatTierLoreLine(ConfigManager.lowTierLore.get(0), 2500));
            assertEquals("§eNotes: \"Special\" ₹2,500 & colons: 100%", LobbyMenu.formatTierLoreLine(ConfigManager.lowTierLore.get(1), 2500));
            assertEquals(1, ConfigManager.arenas.size());
            Arena loadedArena = ConfigManager.arenas.get(0);
            assertEquals("Grand Stadium: East", loadedArena.getName());
            assertEquals("minecraft:the_nether", loadedArena.getDimension());
            assertTrue(loadedArena.hasSpec());
            assertEquals(20.5, loadedArena.getSpecX());
            assertEquals(72.0, loadedArena.getSpecY());
            assertEquals(-35.5, loadedArena.getSpecZ());
        } finally {
            ConfigManager.currencySymbol = prevCurrency;
            ConfigManager.lowTierLore = prevLowLore;
            ConfigManager.arenas.clear();
            ConfigManager.arenas.addAll(prevArenas);
        }
    }

    @Test
    void loadoutRepositoryRoundTripsAndStudioDefaultsMerge(@TempDir Path tempDir) throws Exception {
        Path legacyLoadoutsDir = tempDir.resolve("loadouts");
        Files.createDirectories(legacyLoadoutsDir);
        String legacyIronJson = """
                {
                  "Scizor": {
                    "moves": ["Bullet Punch", "U-turn", "Swords Dance", "Roost"],
                    "ability": "Technician",
                    "nature": "Adamant",
                    "heldItem": "pixelmon:choice_band",
                    "ivs": {"hp": 31, "attack": 31},
                    "evs": {"attack": 252, "hp": 252}
                  }
                }
                """;
        Files.writeString(legacyLoadoutsDir.resolve("iron.json"), legacyIronJson, StandardCharsets.UTF_8);

        LoadoutRepository repo = new LoadoutRepository(legacyLoadoutsDir);
        repo.loadAll();

        LoadoutRepository.LoadoutEntry legacyLoaded = repo.getEntry(DraftTier.IRON, "Scizor").orElseThrow();
        assertEquals("Scizor", legacyLoaded.species);
        assertEquals("", legacyLoaded.form);
        assertEquals(1.0, legacyLoaded.weight);
        assertFalse(legacyLoaded.shiny);

        LoadoutRepository.LoadoutEntry custom = new LoadoutRepository.LoadoutEntry();
        custom.species = "Tyranitar";
        custom.form = "mega";
        custom.ability = "Sand Stream";
        custom.nature = "Jolly";
        custom.heldItem = "pixelmon:tyranitarite";
        custom.moves = List.of("Dragon Dance", "Stone Edge", "Crunch", "Earthquake");
        custom.ivs = Map.of("hp", 31, "attack", 31, "defense", 31, "spatk", 31, "spdef", 31, "speed", 31);
        custom.evs = Map.of("attack", 252, "speed", 252, "hp", 4);
        custom.shiny = true;
        custom.captainOnly = true;
        custom.weight = 2.5;

        assertEquals("Tyranitar_Sand", repo.putEntry(DraftTier.IRON, "Tyranitar_Sand", custom));

        LoadoutRepository.LoadoutEntry edited = repo.getEntry(DraftTier.IRON, "Tyranitar_Sand").orElseThrow();
        edited.nature = "Adamant";
        edited.weight = 3.0;
        repo.putEntry(DraftTier.IRON, "Tyranitar_Sand", edited);

        String clonedKey = repo.cloneEntry(DraftTier.IRON, "Tyranitar_Sand", "").orElseThrow();
        assertEquals("Tyranitar_Sand_copy", clonedKey);

        String promotedKey = repo.moveTier(DraftTier.IRON, clonedKey, DraftTier.SAPPHIRE).orElseThrow();
        assertEquals("Tyranitar_Sand_copy", promotedKey);
        assertTrue(repo.getEntry(DraftTier.IRON, clonedKey).isEmpty());
        assertTrue(repo.getEntry(DraftTier.SAPPHIRE, promotedKey).isPresent());

        assertTrue(repo.deleteEntry(DraftTier.IRON, "Scizor"));
        assertTrue(repo.getEntry(DraftTier.IRON, "Scizor").isEmpty());

        LoadoutRepository reloaded = new LoadoutRepository(legacyLoadoutsDir);
        reloaded.loadAll();

        LoadoutRepository.LoadoutEntry persistedIron = reloaded.getEntry(DraftTier.IRON, "Tyranitar_Sand").orElseThrow();
        assertEquals("Tyranitar", persistedIron.species);
        assertEquals("mega", persistedIron.form);
        assertEquals("Adamant", persistedIron.nature);
        assertTrue(persistedIron.shiny);
        assertTrue(persistedIron.captainOnly);
        assertEquals(3.0, persistedIron.weight);

        LoadoutRepository.LoadoutEntry persistedSapphire = reloaded.getEntry(DraftTier.SAPPHIRE, promotedKey).orElseThrow();
        assertEquals("Tyranitar", persistedSapphire.species);
        assertEquals(3.0, persistedSapphire.weight);

        int prevRerolls = ConfigManager.draftRerollTokens;
        try {
            ConfigManager.loadFromDirectory(tempDir);
            String generatedYaml = Files.readString(tempDir.resolve("pokedraft.yml"), StandardCharsets.UTF_8);
            assertTrue(generatedYaml.contains("draftRerollTokens: 1"));
            assertTrue(generatedYaml.contains("# Number of tactical team reroll tokens granted after drafting (0 = disabled)."));

            ConfigManager.draftRerollTokens = 9;
            ConfigManager.saveToPath(tempDir.resolve("pokedraft.yml"));
            ConfigManager.loadFromDirectory(tempDir);
            assertEquals(5, ConfigManager.draftRerollTokens);

            GuiThemeConfig theme = ConfigManager.guiTheme;
            assertEquals("\uF830\uE006", theme.studioHubTitle.resourcePackTitle);
            assertEquals("Draft Studio | Hub", theme.studioHubTitle.vanillaTitle);
            assertEquals("\uF830\uE007", theme.studioBrowserTitle.resourcePackTitle);
            assertEquals("Draft Studio | Roster", theme.studioBrowserTitle.vanillaTitle);
            assertEquals("\uF830\uE008", theme.studioInspectorTitle.resourcePackTitle);
            assertEquals("Draft Studio | Editor", theme.studioInspectorTitle.vanillaTitle);
            assertEquals("\uF830\uE009", theme.tacticalTeamTitle.resourcePackTitle);
            assertEquals("PokeDraft | Your Squad", theme.tacticalTeamTitle.vanillaTitle);
        } finally {
            ConfigManager.draftRerollTokens = prevRerolls;
        }
    }

    @Test
    void showdownSetParserHandlesMultiSetFormsItemsAndIvs() {
        String paste = """
                Frosty (Ninetales-Alola) (F) @ Choice Scarf
                Ability: Snow Warning
                Shiny: Yes
                EVs: 4 Def / 252 SpA / 252 Spe
                Timid Nature
                IVs: 0 Atk
                - Blizzard
                - Freeze-Dry
                - Moonblast
                - Aurora Veil

                Garchomp-Mega @ Garchompite
                Ability: Sand Force
                EVs: 252 Atk / 4 SpD / 252 Spe
                Jolly Nature
                - Earthquake
                - Scale Shot
                - Swords Dance
                - Fire Fang

                Ho-Oh (M) @ Heavy-Duty Boots
                Ability: Regenerator
                EVs: 248 HP / 208 Def / 52 SpD
                Impish Nature
                - Sacred Fire
                - Brave Bird
                - Recover
                - Whirlwind
                """;

        List<LoadoutRepository.LoadoutEntry> sets = ShowdownSetParser.parseSets(paste);
        assertEquals(3, sets.size());

        LoadoutRepository.LoadoutEntry s1 = sets.get(0);
        assertEquals("Ninetales", s1.species);
        assertEquals("alolan", s1.form);
        assertEquals("pixelmon:choice_scarf", s1.heldItem);
        assertEquals("Snow Warning", s1.ability);
        assertTrue(s1.shiny);
        assertEquals("Timid", s1.nature);
        assertEquals(0, s1.ivs.get("attack"));
        assertEquals(31, s1.ivs.get("spatk"));
        assertEquals(252, s1.evs.get("spatk"));
        assertEquals(252, s1.evs.get("speed"));
        assertEquals(4, s1.evs.get("defense"));
        assertEquals(0, s1.evs.get("hp"));
        assertEquals(List.of("Blizzard", "Freeze-Dry", "Moonblast", "Aurora Veil"), s1.moves);

        LoadoutRepository.LoadoutEntry s2 = sets.get(1);
        assertEquals("Garchomp", s2.species);
        assertEquals("mega", s2.form);
        assertEquals("pixelmon:garchompite", s2.heldItem);
        assertEquals("Sand Force", s2.ability);
        assertFalse(s2.shiny);
        assertEquals("Jolly", s2.nature);
        assertEquals(List.of("Earthquake", "Scale Shot", "Swords Dance", "Fire Fang"), s2.moves);

        LoadoutRepository.LoadoutEntry s3 = sets.get(2);
        assertEquals("Ho-Oh", s3.species);
        assertEquals("", s3.form);
        assertEquals("pixelmon:heavy_duty_boots", s3.heldItem);

        Map<String, Integer> validEvs = StudioSetInspectorMenu.parseSixStatInput("252/0/4/0/0/252", 252, 510);
        assertEquals(252, validEvs.get("hp"));
        assertEquals(252, validEvs.get("speed"));
        assertEquals(4, validEvs.get("defense"));
        assertEquals(null, StudioSetInspectorMenu.parseSixStatInput("252/252/252/0/0/0", 252, 510));
        assertTrue(StudioNaturePickerMenu.describeModifiers("Timid").contains("+10% Spe"));
    }

    @Test
    void tacticalRerollTokensAndSessionStateWorkCleanly() {
        PlayerData data = new PlayerData(UUID.randomUUID(), "Tester", "low");
        assertEquals(0, data.getRemainingRerollTokens());
        data.setRemainingRerollTokens(2);
        assertEquals(2, data.getRemainingRerollTokens());
        assertTrue(data.consumeRerollToken());
        assertEquals(1, data.getRemainingRerollTokens());
        assertTrue(data.consumeRerollToken());
        assertEquals(0, data.getRemainingRerollTokens());
        assertFalse(data.consumeRerollToken());

        DraftSession session = new DraftSession(data.getPlayerUUID(), 2400);
        assertFalse(session.isRerollActive());
        session.setCompleted(true);
        session.setActiveRerollTargetSlot(3);
        assertTrue(session.isRerollActive());
        session.setActiveRerollTargetSlot(0);
        assertTrue(session.isRerollActive());
        session.setActiveRerollTargetSlot(-1);
        assertFalse(session.isRerollActive());

        assertFalse(DraftEngine.swapRosterSlots(UUID.randomUUID(), 0, 1));
    }

    @Test
    void customOnlyModeDrawsStrictlyFromCustomLoadouts(@TempDir Path tempDir) {
        LoadoutRepository repo = new LoadoutRepository(tempDir);

        LoadoutRepository.LoadoutEntry mewtwo = new LoadoutRepository.LoadoutEntry();
        mewtwo.species = "Mewtwo";
        mewtwo.captainOnly = true;
        mewtwo.weight = 5.0;
        repo.putEntry(DraftTier.APEX, "Mewtwo", mewtwo);

        LoadoutRepository.LoadoutEntry rayquaza = new LoadoutRepository.LoadoutEntry();
        rayquaza.species = "Rayquaza";
        rayquaza.captainOnly = true;
        rayquaza.weight = 2.0;
        repo.putEntry(DraftTier.AMETHYST, "Rayquaza", rayquaza);

        LoadoutRepository.LoadoutEntry garchomp = new LoadoutRepository.LoadoutEntry();
        garchomp.species = "Garchomp";
        garchomp.captainOnly = false;
        garchomp.weight = 3.0;
        repo.putEntry(DraftTier.SAPPHIRE, "Garchomp", garchomp);

        LoadoutRepository.LoadoutEntry scizor = new LoadoutRepository.LoadoutEntry();
        scizor.species = "Scizor";
        scizor.captainOnly = false;
        scizor.weight = 2.0;
        repo.putEntry(DraftTier.EMERALD, "Scizor", scizor);

        LoadoutRepository.LoadoutEntry talonflame = new LoadoutRepository.LoadoutEntry();
        talonflame.species = "Talonflame";
        talonflame.captainOnly = false;
        talonflame.weight = 1.0;
        repo.putEntry(DraftTier.IRON, "Talonflame", talonflame);

        assertEquals(5, DraftPoolManager.getTotalCustomLoadoutCount(repo));

        Map<String, Double> apexOnlyWeights = new LinkedHashMap<>();
        apexOnlyWeights.put("iron", 0.0);
        apexOnlyWeights.put("emerald", 0.0);
        apexOnlyWeights.put("sapphire", 0.0);
        apexOnlyWeights.put("amethyst", 0.0);
        apexOnlyWeights.put("apex", 1.0);

        List<String> defaultPool = List.of("Pikachu", "Bulbasaur", "Charmander", "Squirtle", "Snorlax");
        Set<String> customAllowed = Set.of("mewtwo", "rayquaza", "garchomp", "scizor", "talonflame");

        List<DraftPoolManager.RolledSelection> captainPack = DraftPoolManager.selectPackCandidates(
                "custom_only",
                true,
                Set.of(),
                repo,
                defaultPool,
                apexOnlyWeights,
                s -> true,
                new Random(42L)
        );
        assertEquals(3, captainPack.size());
        Set<String> pickedCaptainNames = new HashSet<>();
        for (DraftPoolManager.RolledSelection sel : captainPack) {
            assertTrue(sel.customSource());
            assertTrue(sel.customLoadout() != null);
            String lower = sel.speciesName().toLowerCase(Locale.ROOT);
            assertTrue(customAllowed.contains(lower));
            assertTrue(pickedCaptainNames.add(lower));
        }

        List<DraftPoolManager.RolledSelection> standardPack = DraftPoolManager.selectPackCandidates(
                "custom_only",
                false,
                Set.of(),
                repo,
                defaultPool,
                apexOnlyWeights,
                s -> true,
                new Random(99L)
        );
        assertEquals(3, standardPack.size());
        Set<String> nonCaptainCustom = Set.of("garchomp", "scizor", "talonflame");
        for (DraftPoolManager.RolledSelection sel : standardPack) {
            assertTrue(sel.customSource());
            assertFalse(sel.customLoadout().captainOnly);
            assertTrue(nonCaptainCustom.contains(sel.speciesName().toLowerCase(Locale.ROOT)));
        }
    }

    @Test
    void hybridModePrioritizesCustomAndFillsRemainingFromDefault(@TempDir Path tempDir) {
        LoadoutRepository repo = new LoadoutRepository(tempDir);

        LoadoutRepository.LoadoutEntry kyogre = new LoadoutRepository.LoadoutEntry();
        kyogre.species = "Kyogre";
        kyogre.captainOnly = false;
        kyogre.weight = 4.0;
        repo.putEntry(DraftTier.APEX, "Kyogre", kyogre);

        Map<String, Double> apexOnlyWeights = new LinkedHashMap<>();
        apexOnlyWeights.put("iron", 0.0);
        apexOnlyWeights.put("emerald", 0.0);
        apexOnlyWeights.put("sapphire", 0.0);
        apexOnlyWeights.put("amethyst", 0.0);
        apexOnlyWeights.put("apex", 1.0);

        List<String> defaultPool = List.of("Gengar", "Dragonite", "Metagross", "Lucario");

        List<DraftPoolManager.RolledSelection> hybridPack = DraftPoolManager.selectPackCandidates(
                "hybrid",
                false,
                Set.of(),
                repo,
                defaultPool,
                apexOnlyWeights,
                s -> true,
                new Random(7L)
        );
        assertEquals(3, hybridPack.size());
        assertTrue(hybridPack.get(0).customSource());
        assertEquals("Kyogre", hybridPack.get(0).speciesName());
        assertTrue(hybridPack.get(0).customLoadout() != null);
        assertFalse(hybridPack.get(1).customSource());
        assertEquals(null, hybridPack.get(1).customLoadout());
        assertFalse(hybridPack.get(2).customSource());
        assertEquals(null, hybridPack.get(2).customLoadout());

        Set<String> uniqueNames = new HashSet<>();
        for (DraftPoolManager.RolledSelection sel : hybridPack) {
            assertTrue(uniqueNames.add(sel.speciesName().toLowerCase(Locale.ROOT)));
        }

        List<DraftPoolManager.RolledSelection> defaultOnlyPack = DraftPoolManager.selectPackCandidates(
                "default_only",
                false,
                Set.of(),
                repo,
                defaultPool,
                apexOnlyWeights,
                s -> true,
                new Random(7L)
        );
        assertEquals(3, defaultOnlyPack.size());
        for (DraftPoolManager.RolledSelection sel : defaultOnlyPack) {
            assertFalse(sel.customSource());
            assertEquals(null, sel.customLoadout());
        }
    }

    @Test
    void draftPoolModeRoundTripsAndAutoMergesInConfigManager(@TempDir Path tempDir) throws Exception {
        String prevMode = ConfigManager.draftPoolMode;
        try {
            assertEquals("hybrid", ConfigManager.normalizeDraftPoolMode(null));
            assertEquals("hybrid", ConfigManager.normalizeDraftPoolMode("invalid_mode"));
            assertEquals("custom_only", ConfigManager.normalizeDraftPoolMode("  CUSTOM_ONLY "));
            assertEquals("default_only", ConfigManager.normalizeDraftPoolMode("Default_Only"));

            ConfigManager.draftPoolMode = "custom_only";
            String generatedYaml = ConfigManager.buildOrganizedYaml();
            assertTrue(generatedYaml.contains("draftPoolMode: \"custom_only\""));

            Map<String, Object> parsed = new Yaml().load(generatedYaml);
            assertEquals("custom_only", parsed.get("draftPoolMode"));

            Map<String, Object> legacyYamlMap = new LinkedHashMap<>();
            legacyYamlMap.put("lowBet", 2500);
            legacyYamlMap.put("currencySymbol", "€");
            boolean merged = ConfigManager.mergeMissingYamlKeys(legacyYamlMap, ConfigManager.createDefaultYamlMap());
            assertTrue(merged);
            assertEquals("hybrid", legacyYamlMap.get("draftPoolMode"));
            assertEquals(2500, legacyYamlMap.get("lowBet"));
            assertEquals("€", legacyYamlMap.get("currencySymbol"));

            Path configFile = tempDir.resolve("pokedraft.yml");
            Files.writeString(configFile, generatedYaml, StandardCharsets.UTF_8);
            Map<String, Object> reloaded = new Yaml().load(Files.readString(configFile, StandardCharsets.UTF_8));
            assertEquals("custom_only", ConfigManager.normalizeDraftPoolMode(String.valueOf(reloaded.get("draftPoolMode"))));
        } finally {
            ConfigManager.draftPoolMode = prevMode;
        }
    }

    @Test
    void tierBstRangesRoundTripAutoMergeAndFilterDefaultPool(@TempDir Path tempDir) throws Exception {
        boolean prevEnforce = ConfigManager.enforceTierBstRanges;
        Map<String, int[]> prevRanges = ConfigManager.tierBstRanges;
        try {
            ConfigManager.enforceTierBstRanges = false;
            Map<String, int[]> customRanges = ConfigManager.createDefaultTierBstRanges();
            customRanges.put("iron", new int[]{400, 470});
            customRanges.put("apex", new int[]{610, 999});
            ConfigManager.tierBstRanges = customRanges;

            String yaml = ConfigManager.buildOrganizedYaml();
            assertTrue(yaml.contains("enforceTierBstRanges: false"));
            assertTrue(yaml.contains("tierBstRanges:"));

            Map<String, Object> parsed = new Yaml().load(yaml);
            assertEquals(Boolean.FALSE, parsed.get("enforceTierBstRanges"));
            @SuppressWarnings("unchecked")
            Map<String, Object> parsedRanges = (Map<String, Object>) parsed.get("tierBstRanges");
            @SuppressWarnings("unchecked")
            Map<String, Object> ironMap = (Map<String, Object>) parsedRanges.get("iron");
            assertEquals(400, ((Number) ironMap.get("min")).intValue());
            assertEquals(470, ((Number) ironMap.get("max")).intValue());

            Map<String, Object> legacyConfig = new LinkedHashMap<>();
            legacyConfig.put("lowBet", 1500);
            boolean merged = ConfigManager.mergeMissingYamlKeys(legacyConfig, ConfigManager.createDefaultYamlMap());
            assertTrue(merged);
            assertEquals(Boolean.TRUE, legacyConfig.get("enforceTierBstRanges"));
            assertTrue(legacyConfig.get("tierBstRanges") instanceof Map<?, ?>);

            ConfigManager.tierBstRanges = ConfigManager.createDefaultTierBstRanges();
            assertEquals("420 - 485", ConfigManager.formatTierBstRange(DraftTier.IRON));
            assertTrue(ConfigManager.isWithinTierBstRange(DraftTier.IRON, 450));
            assertFalse(ConfigManager.isWithinTierBstRange(DraftTier.IRON, 600));

            Map<String, Double> ironOnlyWeights = new LinkedHashMap<>();
            ironOnlyWeights.put("iron", 1.0);
            ironOnlyWeights.put("emerald", 0.0);
            ironOnlyWeights.put("sapphire", 0.0);
            ironOnlyWeights.put("amethyst", 0.0);
            ironOnlyWeights.put("apex", 0.0);

            Map<String, Integer> fakeBsts = Map.of(
                    "Raticate", 413,
                    "Persian", 440,
                    "Fearow", 442,
                    "Raichu", 485,
                    "Dragonite", 600,
                    "Tyranitar", 600
            );
            List<String> pool = List.of("Raticate", "Persian", "Fearow", "Raichu", "Dragonite", "Tyranitar");

            List<DraftPoolManager.RolledSelection> ironPicks = DraftPoolManager.selectPackCandidates(
                    "default_only",
                    false,
                    Set.of(),
                    new LoadoutRepository(tempDir),
                    pool,
                    ironOnlyWeights,
                    s -> true,
                    name -> fakeBsts.getOrDefault(name, 500),
                    true,
                    new Random(123L)
            );
            assertEquals(3, ironPicks.size());
            for (DraftPoolManager.RolledSelection sel : ironPicks) {
                int bst = fakeBsts.getOrDefault(sel.speciesName(), -1);
                assertTrue(bst >= 420 && bst <= 485);
            }

            Map<String, Double> apexOnlyWeights = new LinkedHashMap<>();
            apexOnlyWeights.put("iron", 0.0);
            apexOnlyWeights.put("emerald", 0.0);
            apexOnlyWeights.put("sapphire", 0.0);
            apexOnlyWeights.put("amethyst", 0.0);
            apexOnlyWeights.put("apex", 1.0);

            List<DraftPoolManager.RolledSelection> widenedApexPicks = DraftPoolManager.selectPackCandidates(
                    "default_only",
                    false,
                    Set.of(),
                    new LoadoutRepository(tempDir),
                    pool,
                    apexOnlyWeights,
                    s -> true,
                    name -> fakeBsts.getOrDefault(name, 500),
                    true,
                    new Random(456L)
            );
            assertEquals(3, widenedApexPicks.size());
        } finally {
            ConfigManager.enforceTierBstRanges = prevEnforce;
            ConfigManager.tierBstRanges = prevRanges;
        }
    }

    @Test
    void studioHubSlotRoutingMapsAllTiersAndUtilityButtonsCleanly() {
        assertEquals("tier:iron", StudioHubMenu.describeSlotTarget(9));
        assertEquals("tier:emerald", StudioHubMenu.describeSlotTarget(11));
        assertEquals("tier:sapphire", StudioHubMenu.describeSlotTarget(13));
        assertEquals("tier:amethyst", StudioHubMenu.describeSlotTarget(15));
        assertEquals("tier:apex", StudioHubMenu.describeSlotTarget(17));
        assertEquals("whitelist", StudioHubMenu.describeSlotTarget(37));
        assertEquals("blacklist", StudioHubMenu.describeSlotTarget(39));
        assertEquals("weights", StudioHubMenu.describeSlotTarget(41));
        assertEquals("test_pack", StudioHubMenu.describeSlotTarget(43));
        assertEquals("reload", StudioHubMenu.describeSlotTarget(45));
        assertEquals("close", StudioHubMenu.describeSlotTarget(53));
        assertEquals("", StudioHubMenu.describeSlotTarget(0));
    }

    @Test
    void studioBstRangesMenuAdjustmentsClampBoundsProperly() {
        Map<String, int[]> prevRanges = ConfigManager.tierBstRanges;
        try {
            ConfigManager.tierBstRanges = ConfigManager.createDefaultTierBstRanges();
            StudioBstRangesMenu.adjustTierBstBound(DraftTier.IRON, false, 30);
            assertEquals(450, ConfigManager.getTierBstRange(DraftTier.IRON)[0]);
            StudioBstRangesMenu.adjustTierBstBound(DraftTier.IRON, false, 500);
            assertEquals(485, ConfigManager.getTierBstRange(DraftTier.IRON)[0]);
            StudioBstRangesMenu.adjustTierBstBound(DraftTier.IRON, true, -200);
            assertEquals(485, ConfigManager.getTierBstRange(DraftTier.IRON)[1]);
            StudioBstRangesMenu.adjustTierBstBound(DraftTier.APEX, true, 500);
            assertEquals(999, ConfigManager.getTierBstRange(DraftTier.APEX)[1]);
        } finally {
            ConfigManager.tierBstRanges = prevRanges;
        }
    }

    @Test
    void databaseManagerPersistsStatsEloAndLeaderboardsToSqlite(@TempDir Path tempDir) {
        String jdbcUrl = "jdbc:sqlite:" + tempDir.resolve("stats_test.db").toAbsolutePath();
        UUID winnerId = UUID.randomUUID();
        UUID loserId = UUID.randomUUID();
        try {
            DatabaseManager.initWithJdbcUrl(jdbcUrl);
            DatabaseManager.recordTournamentParticipation(List.of(
                    Map.entry(winnerId, "Alice"),
                    Map.entry(loserId, "Bob")
            ));
            DatabaseManager.recordMatchResult(winnerId, "Alice", loserId, "Bob");
            DatabaseManager.recordTournamentWin(winnerId, "Alice");
            DatabaseManager.recordEarnings(winnerId, "Alice", 5000L);
            DatabaseManager.shutdown();

            DatabaseManager.initWithJdbcUrl(jdbcUrl);
            DatabaseManager.PlayerStats alice = DatabaseManager.getStats(winnerId);
            DatabaseManager.PlayerStats bob = DatabaseManager.getStats(loserId);

            assertEquals(1, alice.matchesWon());
            assertEquals(0, alice.matchesLost());
            assertEquals(1, alice.tournamentsWon());
            assertEquals(1, alice.tournamentsPlayed());
            assertEquals(5000L, alice.totalEarnings());
            assertEquals(1, alice.currentStreak());
            assertEquals(1, alice.bestStreak());
            assertEquals(1016, alice.elo());

            assertEquals(0, bob.matchesWon());
            assertEquals(1, bob.matchesLost());
            assertEquals(0, bob.tournamentsWon());
            assertEquals(1, bob.tournamentsPlayed());
            assertEquals(0, bob.currentStreak());
            assertEquals(984, bob.elo());

            List<DatabaseManager.PlayerStats> topElo = DatabaseManager.getLeaderboard("elo");
            assertEquals(2, topElo.size());
            assertEquals("Alice", topElo.get(0).playerName());
            assertEquals("Bob", topElo.get(1).playerName());
        } finally {
            DatabaseManager.shutdown();
        }
    }
}
