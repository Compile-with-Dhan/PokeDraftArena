package com.rarecandy.pokedraft.gui.studio;

import com.mojang.logging.LogUtils;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.draft.DraftPoolManager;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ClickType;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class StudioWeightsMenu {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int[] CAPTAIN_SLOTS = {11, 12, 13, 14, 15};
    private static final int[] STANDARD_SLOTS = {20, 21, 22, 23, 24};
    private static final int SLOT_CAPTAIN_BST = 29;
    private static final int SLOT_STANDARD_BST = 31;
    private static final int SLOT_SHINY_CHANCE = 33;
    private static final int SLOT_ENFORCE_BST = 38;
    private static final int SLOT_POOL_MODE = 40;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_SAVE_RELOAD = 49;
    private static final int SLOT_CLOSE = 53;

    private static final int[] SHINY_STEPS = {64, 128, 256, 512, 1024, 2048, 4096, 8192};

    private StudioWeightsMenu() {
    }

    public static void open(ServerPlayer player) {
        if (player == null) {
            return;
        }
        SimpleContainer container = new SimpleContainer(54);
        render(container);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.studioBrowserTitle.resolve(theme.useResourcePack),
                (slotId, button, clickType) -> handleClick(player, container, slotId, button, clickType),
                null
        );
    }

    private static void render(SimpleContainer container) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        StudioUiHelper.fillBackground(container, theme);

        renderWeightRow(container, theme, CAPTAIN_SLOTS, ConfigManager.captainTierWeights, "Captain");
        renderWeightRow(container, theme, STANDARD_SLOTS, ConfigManager.standardTierWeights, "Standard");

        container.setItem(SLOT_CAPTAIN_BST, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:golden_sword",
                "§6§lCaptain Min BST: §f" + ConfigManager.captainMinBst,
                List.of(
                        "§7Minimum Base Stat Total required",
                        "§7for Slot 1 Captain Packs.",
                        " ",
                        "§aLeft-Click: §f+10 BST",
                        "§cRight-Click: §f-10 BST"
                ),
                false
        ));

        container.setItem(SLOT_STANDARD_BST, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:iron_sword",
                "§b§lStandard Min BST: §f" + ConfigManager.standardMinBst,
                List.of(
                        "§7Minimum Base Stat Total required",
                        "§7for Slots 2-6 Standard Packs.",
                        " ",
                        "§aLeft-Click: §f+10 BST",
                        "§cRight-Click: §f-10 BST"
                ),
                false
        ));

        int currentShiny = Math.max(1, ConfigManager.shinyChance);
        container.setItem(SLOT_SHINY_CHANCE, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:nether_star",
                "§d§lGlobal Shiny Odds: §f1/" + currentShiny,
                List.of(
                        "§7Fallback denominator for shiny rolls",
                        "§7across draft packs.",
                        " ",
                        "§aLeft-Click: §7Next step",
                        "§cRight-Click: §7Previous step",
                        "§8Steps: 64..8192"
                ),
                true
        ));

        boolean enforceBands = ConfigManager.enforceTierBstRanges;
        List<String> bstBandLore = new ArrayList<>();
        bstBandLore.add("§7Status: " + (enforceBands ? "§aON §7(Default rolls match tier BST)" : "§cOFF §7(Flat Captain/Standard floors only)"));
        bstBandLore.add(" ");
        for (DraftTier tier : DraftTier.values()) {
            bstBandLore.add(GuiThemeConfig.tierLegacyColor(tier) + GuiThemeConfig.tierDisplayName(tier)
                    + "§7: §f" + ConfigManager.formatTierBstRange(tier));
        }
        bstBandLore.add(" ");
        bstBandLore.add("§8Custom loadouts/<tier>.json sets always bypass.");
        bstBandLore.add("§aLeft-Click: §fToggle ON / OFF & Save");
        bstBandLore.add("§bRight-Click: §fEdit Per-Tier Min/Max Ranges");

        container.setItem(SLOT_ENFORCE_BST, StudioUiHelper.socketItemButton(
                theme,
                enforceBands ? "minecraft:anvil" : "minecraft:damaged_anvil",
                "§b§lTier BST Ranges: " + (enforceBands ? "§aON" : "§cOFF"),
                bstBandLore,
                enforceBands
        ));

        String poolMode = ConfigManager.normalizeDraftPoolMode(ConfigManager.draftPoolMode);
        String poolModeLabel = ConfigManager.formatDraftPoolModeLabel(poolMode);
        int customSets = DraftPoolManager.getTotalCustomLoadoutCount();
        List<String> poolLore = new ArrayList<>();
        poolLore.add("§7Active Mode: §e" + poolModeLabel);
        poolLore.add("§7Total Custom Sets: §b" + customSets + " entries");
        poolLore.add(" ");
        if ("custom_only".equals(poolMode)) {
            poolLore.add("§aRolls strictly from custom loadouts/*.json vaults.");
            if (customSets < 18) {
                poolLore.add("§e⚠ Warning: Less than 18 custom sets across vaults!");
            }
        } else if ("default_only".equals(poolMode)) {
            poolLore.add("§cIgnores custom vaults; uses pure default rolls.");
        } else {
            poolLore.add("§7Custom vaults rolled first; default pool fills gaps.");
        }
        poolLore.add(" ");
        poolLore.add("§aLeft-Click: §fCycle HYBRID -> CUSTOM ONLY -> DEFAULT ONLY");

        String poolIcon = "custom_only".equals(poolMode)
                ? "minecraft:ender_chest"
                : ("default_only".equals(poolMode) ? "minecraft:compass" : "minecraft:hopper");

        container.setItem(SLOT_POOL_MODE, StudioUiHelper.socketItemButton(
                theme,
                poolIcon,
                "§b§lDraft Pool Mode: §e" + poolModeLabel,
                poolLore,
                "custom_only".equals(poolMode)
        ));

        container.setItem(SLOT_BACK, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:arrow",
                "§e§lBack to Studio Hub",
                List.of("§7Return to Draft Studio Admin Hub."),
                false
        ));

        container.setItem(SLOT_SAVE_RELOAD, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:emerald_block",
                "§a§lSave & Reload Pools",
                List.of(
                        "§7Writes weights, BST floors, and",
                        "§7shiny chance to pokedraft.yml,",
                        "§7then rebuilds draft pools.",
                        " ",
                        "§eClick to save & apply"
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

    private static void renderWeightRow(
            SimpleContainer container,
            GuiThemeConfig theme,
            int[] slots,
            Map<String, Double> weightMap,
            String poolLabel
    ) {
        double totalSum = sumWeights(weightMap);
        DraftTier[] tiers = DraftTier.values();
        for (int i = 0; i < tiers.length && i < slots.length; i++) {
            DraftTier tier = tiers[i];
            double weight = weightMap.getOrDefault(tier.getKey(), 0.0);
            double pct = totalSum > 0.0 ? (weight / totalSum) * 100.0 : 20.0;
            String color = GuiThemeConfig.tierLegacyColor(tier);
            String name = GuiThemeConfig.tierDisplayName(tier);

            container.setItem(slots[i], theme.buildIcon(
                    theme.getTierIcon(tier),
                    Component.literal(color + "§l" + poolLabel + " • " + name),
                    List.of(
                            Component.literal("§7Weight: §e" + String.format(Locale.ROOT, "%.2f", weight)),
                            Component.literal("§7Share: §b" + String.format(Locale.ROOT, "%.1f%%", pct)
                                    + " §8(Sum: " + String.format(Locale.ROOT, "%.2f", totalSum) + ")"),
                            Component.literal(" "),
                            Component.literal("§aLeft-Click: §f+0.05  §8| §aShift+Left: §f+0.01"),
                            Component.literal("§cRight-Click: §f-0.05 §8| §cShift+Right: §f-0.01")
                    ),
                    tier == DraftTier.APEX,
                    false
            ));
        }
    }

    private static void handleClick(
            ServerPlayer player,
            SimpleContainer container,
            int slotId,
            int button,
            ClickType clickType
    ) {
        if (slotId == SLOT_BACK) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioHubMenu.open(player));
            return;
        }
        if (slotId == SLOT_CLOSE) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.closeMenu(player);
            return;
        }
        if (slotId == SLOT_SAVE_RELOAD) {
            ConfigManager.save();
            DraftPoolManager.invalidateCache();
            try {
                DraftPoolManager.rebuildPools();
            } catch (Throwable t) {
                LOGGER.error("[PokeDraft] Failed to rebuild draft pools from Weights menu", t);
                player.sendSystemMessage(Component.literal("§c[Draft Studio] Pool rebuild warning: " + SafeContainerMenu.describeError(t)));
            }
            StudioUiHelper.playSuccess(player);
            player.sendSystemMessage(Component.literal("§a[Draft Studio] Saved weights & BST settings to pokedraft.yml and rebuilt draft pools."));
            render(container);
            SafeContainerMenu.refresh(player);
            return;
        }

        boolean isShift = clickType == ClickType.QUICK_MOVE;
        double magnitude = isShift ? 0.01 : 0.05;
        double delta = (button == 1 ? -1.0 : 1.0) * magnitude;

        DraftTier[] tiers = DraftTier.values();
        for (int i = 0; i < tiers.length && i < CAPTAIN_SLOTS.length; i++) {
            if (slotId == CAPTAIN_SLOTS[i]) {
                adjustWeight(ConfigManager.captainTierWeights, tiers[i], delta);
                StudioUiHelper.playClick(player);
                render(container);
                SafeContainerMenu.refresh(player);
                return;
            }
            if (slotId == STANDARD_SLOTS[i]) {
                adjustWeight(ConfigManager.standardTierWeights, tiers[i], delta);
                StudioUiHelper.playClick(player);
                render(container);
                SafeContainerMenu.refresh(player);
                return;
            }
        }

        if (slotId == SLOT_CAPTAIN_BST) {
            int step = button == 1 ? -10 : 10;
            ConfigManager.captainMinBst = Math.max(0, Math.min(1000, ConfigManager.captainMinBst + step));
            StudioUiHelper.playClick(player);
            render(container);
            SafeContainerMenu.refresh(player);
        } else if (slotId == SLOT_STANDARD_BST) {
            int step = button == 1 ? -10 : 10;
            ConfigManager.standardMinBst = Math.max(0, Math.min(1000, ConfigManager.standardMinBst + step));
            StudioUiHelper.playClick(player);
            render(container);
            SafeContainerMenu.refresh(player);
        } else if (slotId == SLOT_SHINY_CHANCE) {
            int idx = findNearestShinyStepIndex(ConfigManager.shinyChance);
            if (button == 1) {
                idx = (idx - 1 + SHINY_STEPS.length) % SHINY_STEPS.length;
            } else {
                idx = (idx + 1) % SHINY_STEPS.length;
            }
            ConfigManager.shinyChance = SHINY_STEPS[idx];
            StudioUiHelper.playClick(player);
            render(container);
            SafeContainerMenu.refresh(player);
        } else if (slotId == SLOT_ENFORCE_BST) {
            if (button == 1) {
                StudioUiHelper.playClick(player);
                StudioUiHelper.switchTo(player, () -> StudioBstRangesMenu.open(player));
                return;
            }
            ConfigManager.enforceTierBstRanges = !ConfigManager.enforceTierBstRanges;
            ConfigManager.save();
            DraftPoolManager.invalidateCache();
            try {
                DraftPoolManager.rebuildPools();
            } catch (Throwable t) {
                LOGGER.error("[PokeDraft] Failed to rebuild draft pools after tier BST toggle", t);
                player.sendSystemMessage(Component.literal("§c[Draft Studio] Pool rebuild warning: " + SafeContainerMenu.describeError(t)));
            }
            StudioUiHelper.playClick(player);
            render(container);
            SafeContainerMenu.refresh(player);
        } else if (slotId == SLOT_POOL_MODE) {
            ConfigManager.cycleDraftPoolMode();
            ConfigManager.save();
            DraftPoolManager.invalidateCache();
            try {
                DraftPoolManager.rebuildPools();
            } catch (Throwable t) {
                LOGGER.error("[PokeDraft] Failed to rebuild draft pools after pool mode switch", t);
                player.sendSystemMessage(Component.literal("§c[Draft Studio] Pool rebuild warning: " + SafeContainerMenu.describeError(t)));
            }
            StudioUiHelper.playClick(player);
            render(container);
            SafeContainerMenu.refresh(player);
        }
    }

    private static void adjustWeight(Map<String, Double> map, DraftTier tier, double delta) {
        double current = map.getOrDefault(tier.getKey(), 0.0);
        double updated = Math.max(0.0, Math.round((current + delta) * 100.0) / 100.0);
        map.put(tier.getKey(), updated);
    }

    private static double sumWeights(Map<String, Double> weights) {
        double sum = 0.0;
        for (DraftTier tier : DraftTier.values()) {
            sum += Math.max(0.0, weights.getOrDefault(tier.getKey(), 0.0));
        }
        return sum;
    }

    private static int findNearestShinyStepIndex(int current) {
        int bestIdx = 6;
        int bestDiff = Integer.MAX_VALUE;
        for (int i = 0; i < SHINY_STEPS.length; i++) {
            int diff = Math.abs(SHINY_STEPS[i] - current);
            if (diff < bestDiff) {
                bestDiff = diff;
                bestIdx = i;
            }
        }
        return bestIdx;
    }
}
