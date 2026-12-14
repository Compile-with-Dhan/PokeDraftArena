package com.rarecandy.pokedraft.gui.studio;

import com.mojang.logging.LogUtils;
import com.rarecandy.pokedraft.compat.EconomyBridge;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.LoadoutRepository;
import com.rarecandy.pokedraft.draft.DraftPoolManager;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.LobbyMenu;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import com.rarecandy.pokedraft.gui.StudioChatInputManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class StudioHubMenu {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int[] TIER_SLOTS = {9, 11, 13, 15, 17};
    private static final int SLOT_WHITELIST = 37;
    private static final int SLOT_BLACKLIST = 39;
    private static final int SLOT_WEIGHTS = 41;
    private static final int SLOT_TEST_PACK = 43;
    private static final int SLOT_RELOAD = 45;
    private static final int SLOT_CLOSE = 53;

    private StudioHubMenu() {
    }

    public static void open(ServerPlayer player) {
        if (player == null) {
            return;
        }
        StudioChatInputManager.cancelPrompt(player.getUUID());
        SimpleContainer container = new SimpleContainer(54);
        render(container);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.studioHubTitle.resolve(theme.useResourcePack),
                (slotId, button, clickType) -> handleClick(player, container, slotId),
                null
        );
    }

    private static void render(SimpleContainer container) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        StudioUiHelper.fillBackground(container, theme);

        LoadoutRepository repo = LoadoutRepository.getDefault();
        double captainSum = sumWeights(ConfigManager.captainTierWeights);
        double standardSum = sumWeights(ConfigManager.standardTierWeights);

        DraftTier[] tiers = DraftTier.values();
        for (int i = 0; i < tiers.length && i < TIER_SLOTS.length; i++) {
            DraftTier tier = tiers[i];
            int count = repo.getEntries(tier).size();
            double capPct = formatWeightPct(ConfigManager.captainTierWeights, tier, captainSum);
            double stdPct = formatWeightPct(ConfigManager.standardTierWeights, tier, standardSum);
            String color = GuiThemeConfig.tierLegacyColor(tier);
            String name = GuiThemeConfig.tierDisplayName(tier);

            List<Component> lore = new ArrayList<>();
            lore.add(Component.literal("§7Curated Sets: §f" + count));
            lore.add(Component.literal("§7BST Range: §b" + ConfigManager.formatTierBstRange(tier)));
            lore.add(Component.literal("§7Captain Roll Share: §6" + String.format(Locale.ROOT, "%.1f%%", capPct)));
            lore.add(Component.literal("§7Standard Roll Share: §b" + String.format(Locale.ROOT, "%.1f%%", stdPct)));
            lore.add(Component.literal(" "));
            lore.add(Component.literal("§eClick to open " + name + " Roster"));

            container.setItem(TIER_SLOTS[i], theme.buildIcon(
                    theme.getTierIcon(tier),
                    Component.literal(color + "§l" + name + " Vault"),
                    lore,
                    tier == DraftTier.APEX,
                    false
            ));
        }

        container.setItem(SLOT_WHITELIST, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:name_tag",
                "§b§lCaptain Whitelist",
                List.of(
                        "§7Force-eligible species for Slot 1 Captain Packs.",
                        "§7Current Entries: §b" + ConfigManager.captainWhitelist.size(),
                        " ",
                        "§eClick to browse & edit whitelist"
                ),
                false
        ));

        container.setItem(SLOT_BLACKLIST, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:barrier",
                "§c§lSpecies Blacklist",
                List.of(
                        "§7Species banned from all Draft Packs.",
                        "§7Current Entries: §c" + ConfigManager.speciesBlacklist.size(),
                        " ",
                        "§eClick to browse & edit blacklist"
                ),
                false
        ));

        container.setItem(SLOT_WEIGHTS, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:comparator",
                "§6§lWeights & BST Tuner",
                List.of(
                        "§7Draft Pool Mode: §e" + ConfigManager.formatDraftPoolModeLabel(ConfigManager.draftPoolMode),
                        "§7Tier BST Ranges: " + (ConfigManager.enforceTierBstRanges ? "§aON" : "§cOFF"),
                        "§7Captain Min BST: §6" + ConfigManager.captainMinBst,
                        "§7Standard Min BST: §b" + ConfigManager.standardMinBst,
                        "§7Global Shiny Odds: §d1/" + Math.max(1, ConfigManager.shinyChance),
                        " ",
                        "§eClick to tune tier weights, mode & floors"
                ),
                false
        ));

        container.setItem(SLOT_TEST_PACK, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:bundle",
                "§a§lTest Pack Simulator",
                List.of(
                        "§7Preview live 3-choice packs using",
                        "§7your active pools, weights & loadouts.",
                        "§8Dry-run only (touches no player state).",
                        " ",
                        "§eClick to launch pack simulator"
                ),
                true
        ));

        container.setItem(SLOT_RELOAD, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:nether_star",
                "§b§lLive Reload Config & Pools",
                List.of(
                        "§7Reloads pokedraft.yml, gui_theme.json,",
                        "§7loadouts/*.json, and rebuilds draft pools.",
                        " ",
                        "§eClick to reload now"
                ),
                true
        ));

        container.setItem(SLOT_CLOSE, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:crimson_door",
                "§c§lClose Studio",
                List.of("§7Exit Draft Studio."),
                false
        ));
    }

    private static void handleClick(ServerPlayer player, SimpleContainer container, int slotId) {
        DraftTier[] tiers = DraftTier.values();
        for (int i = 0; i < tiers.length && i < TIER_SLOTS.length; i++) {
            if (slotId == TIER_SLOTS[i]) {
                StudioUiHelper.playClick(player);
                DraftTier selected = tiers[i];
                StudioUiHelper.switchTo(player, () -> StudioTierBrowserMenu.open(player, selected));
                return;
            }
        }

        if (slotId == SLOT_WHITELIST) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioSpeciesListMenu.openWhitelist(player));
        } else if (slotId == SLOT_BLACKLIST) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioSpeciesListMenu.openBlacklist(player));
        } else if (slotId == SLOT_WEIGHTS) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioWeightsMenu.open(player));
        } else if (slotId == SLOT_TEST_PACK) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioTestPackMenu.open(player));
        } else if (slotId == SLOT_RELOAD) {
            ConfigManager.loadConfig();
            EconomyBridge.init();
            DraftPoolManager.invalidateCache();
            try {
                DraftPoolManager.rebuildPools();
            } catch (Throwable t) {
                LOGGER.error("[PokeDraft] Failed to rebuild draft pools during reload", t);
                player.sendSystemMessage(Component.literal("§c[Draft Studio] Pool rebuild warning: " + SafeContainerMenu.describeError(t)));
            }
            LobbyMenu.refreshAllOpen();
            StudioUiHelper.playSuccess(player);
            player.sendSystemMessage(Component.literal("§a[Draft Studio] Configuration, loadouts, theme, and draft pools reloaded."));
            StudioUiHelper.switchTo(player, () -> open(player));
        } else if (slotId == SLOT_CLOSE) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.closeMenu(player);
        }
    }

    public static String describeSlotTarget(int slotId) {
        DraftTier[] tiers = DraftTier.values();
        for (int i = 0; i < tiers.length && i < TIER_SLOTS.length; i++) {
            if (slotId == TIER_SLOTS[i]) {
                return "tier:" + tiers[i].getKey();
            }
        }
        if (slotId == SLOT_WHITELIST) return "whitelist";
        if (slotId == SLOT_BLACKLIST) return "blacklist";
        if (slotId == SLOT_WEIGHTS) return "weights";
        if (slotId == SLOT_TEST_PACK) return "test_pack";
        if (slotId == SLOT_RELOAD) return "reload";
        if (slotId == SLOT_CLOSE) return "close";
        return "";
    }

    private static double sumWeights(Map<String, Double> weights) {
        double sum = 0.0;
        for (DraftTier tier : DraftTier.values()) {
            double val = weights != null ? Math.max(0.0, weights.getOrDefault(tier.getKey(), 0.0)) : 1.0;
            sum += val;
        }
        return sum;
    }

    private static double formatWeightPct(Map<String, Double> weights, DraftTier tier, double sum) {
        if (sum <= 0.0) {
            return 20.0;
        }
        double val = weights != null ? Math.max(0.0, weights.getOrDefault(tier.getKey(), 0.0)) : 1.0;
        return (val / sum) * 100.0;
    }
}
