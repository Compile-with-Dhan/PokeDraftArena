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

public final class StudioBstRangesMenu {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int[] MIN_SLOTS = {11, 12, 13, 14, 15};
    private static final int[] MAX_SLOTS = {20, 21, 22, 23, 24};
    private static final int SLOT_TOGGLE_ENFORCE = 31;
    private static final int SLOT_RESET_DEFAULTS = 40;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_SAVE_RELOAD = 49;
    private static final int SLOT_CLOSE = 53;

    private StudioBstRangesMenu() {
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

        DraftTier[] tiers = DraftTier.values();
        for (int i = 0; i < tiers.length && i < MIN_SLOTS.length; i++) {
            DraftTier tier = tiers[i];
            int[] range = ConfigManager.getTierBstRange(tier);
            String color = GuiThemeConfig.tierLegacyColor(tier);
            String name = GuiThemeConfig.tierDisplayName(tier);

            container.setItem(MIN_SLOTS[i], theme.buildIcon(
                    theme.getTierIcon(tier),
                    Component.literal(color + "§l" + name + " §7Min BST: §a" + range[0]),
                    List.of(
                            Component.literal("§7Active Range: §f" + range[0] + " - " + range[1]),
                            Component.literal(" "),
                            Component.literal("§aLeft-Click: §f+10  §8| §aShift+Left: §f+50"),
                            Component.literal("§cRight-Click: §f-10 §8| §cShift+Right: §f-50")
                    ),
                    false,
                    false
            ));

            container.setItem(MAX_SLOTS[i], StudioUiHelper.socketItemButton(
                    theme,
                    "minecraft:iron_ingot",
                    color + "§l" + name + " §7Max BST: §b" + range[1],
                    List.of(
                            "§7Active Range: §f" + range[0] + " - " + range[1],
                            " ",
                            "§aLeft-Click: §f+10  §8| §aShift+Left: §f+50",
                            "§cRight-Click: §f-10 §8| §cShift+Right: §f-50"
                    ),
                    false
            ));
        }

        boolean enforce = ConfigManager.enforceTierBstRanges;
        List<String> enforceLore = new ArrayList<>();
        enforceLore.add("§7Status: " + (enforce ? "§aON §7(Default rolls match tier BST)" : "§cOFF §7(Flat Captain/Standard floors only)"));
        enforceLore.add("§8Custom sets in loadouts/*.json never filter out.");
        enforceLore.add(" ");
        enforceLore.add("§eLeft-Click: §fToggle ON / OFF");
        container.setItem(SLOT_TOGGLE_ENFORCE, StudioUiHelper.socketItemButton(
                theme,
                enforce ? "minecraft:anvil" : "minecraft:damaged_anvil",
                "§b§lEnforce Tier BST Ranges: " + (enforce ? "§aON" : "§cOFF"),
                enforceLore,
                enforce
        ));

        container.setItem(SLOT_RESET_DEFAULTS, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:clock",
                "§e§lReset Default BST Bands",
                List.of(
                        "§7Restores standard commercial bands:",
                        "§7Iron: §f420-485 §8| §aEmerald: §f485-525",
                        "§9Sapphire: §f525-565 §8| §5Amethyst: §f565-600",
                        "§6Apex: §f600-999",
                        " ",
                        "§eClick to restore defaults"
                ),
                false
        ));

        container.setItem(SLOT_BACK, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:arrow",
                "§e§lBack to Weights Tuner",
                List.of("§7Return to Weights & BST Tuner."),
                false
        ));

        container.setItem(SLOT_SAVE_RELOAD, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:emerald_block",
                "§a§lSave & Rebuild Pools",
                List.of(
                        "§7Saves tierBstRanges & enforcement toggle",
                        "§7to pokedraft.yml and rebuilds draft pools.",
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

    private static void handleClick(
            ServerPlayer player,
            SimpleContainer container,
            int slotId,
            int button,
            ClickType clickType
    ) {
        if (slotId == SLOT_BACK) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioWeightsMenu.open(player));
            return;
        }
        if (slotId == SLOT_CLOSE) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.closeMenu(player);
            return;
        }
        if (slotId == SLOT_TOGGLE_ENFORCE) {
            ConfigManager.enforceTierBstRanges = !ConfigManager.enforceTierBstRanges;
            StudioUiHelper.playClick(player);
            render(container);
            SafeContainerMenu.refresh(player);
            return;
        }
        if (slotId == SLOT_RESET_DEFAULTS) {
            ConfigManager.tierBstRanges = ConfigManager.createDefaultTierBstRanges();
            StudioUiHelper.playConfirm(player);
            render(container);
            SafeContainerMenu.refresh(player);
            return;
        }
        if (slotId == SLOT_SAVE_RELOAD) {
            ConfigManager.save();
            DraftPoolManager.invalidateCache();
            try {
                DraftPoolManager.rebuildPools();
            } catch (Throwable t) {
                LOGGER.error("[PokeDraft] Failed to rebuild draft pools after saving tier BST ranges", t);
                player.sendSystemMessage(Component.literal("§c[Draft Studio] Pool rebuild warning: " + SafeContainerMenu.describeError(t)));
            }
            StudioUiHelper.playSuccess(player);
            player.sendSystemMessage(Component.literal("§a[Draft Studio] Saved tier BST ranges to pokedraft.yml and rebuilt draft pools."));
            render(container);
            SafeContainerMenu.refresh(player);
            return;
        }

        boolean isShift = clickType == ClickType.QUICK_MOVE;
        int magnitude = isShift ? 50 : 10;
        int delta = (button == 1 ? -1 : 1) * magnitude;

        DraftTier[] tiers = DraftTier.values();
        for (int i = 0; i < tiers.length && i < MIN_SLOTS.length; i++) {
            if (slotId == MIN_SLOTS[i]) {
                adjustTierBstBound(tiers[i], false, delta);
                StudioUiHelper.playClick(player);
                render(container);
                SafeContainerMenu.refresh(player);
                return;
            }
            if (slotId == MAX_SLOTS[i]) {
                adjustTierBstBound(tiers[i], true, delta);
                StudioUiHelper.playClick(player);
                render(container);
                SafeContainerMenu.refresh(player);
                return;
            }
        }
    }

    public static void adjustTierBstBound(DraftTier tier, boolean adjustMax, int delta) {
        if (tier == null) {
            return;
        }
        if (ConfigManager.tierBstRanges == null) {
            ConfigManager.tierBstRanges = ConfigManager.createDefaultTierBstRanges();
        }
        int[] current = ConfigManager.getTierBstRange(tier);
        int min = current[0];
        int max = current[1];
        if (adjustMax) {
            max = Math.max(min, Math.min(999, max + delta));
        } else {
            min = Math.max(0, Math.min(max, min + delta));
        }
        ConfigManager.tierBstRanges.put(tier.getKey(), new int[]{min, max});
    }
}
