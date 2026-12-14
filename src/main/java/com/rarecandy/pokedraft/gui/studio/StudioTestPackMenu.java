package com.rarecandy.pokedraft.gui.studio;

import com.mojang.logging.LogUtils;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.draft.DraftOption;
import com.rarecandy.pokedraft.draft.DraftPoolManager;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

public final class StudioTestPackMenu {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int[] CREST_SLOTS = {10, 13, 16};
    private static final int[] SPRITE_SLOTS = {19, 22, 25};
    private static final int[] ACTION_SLOTS = {28, 31, 34};

    private static final int SLOT_MODE_TOGGLE = 0;
    private static final int SLOT_POOL_STATS = 4;
    private static final int SLOT_BACK = 46;
    private static final int SLOT_ROLL_NEW = 49;
    private static final int SLOT_CLOSE = 52;

    private static final class SimState {
        boolean captainMode = true;
        List<DraftOption> currentOptions = List.of();
    }

    private StudioTestPackMenu() {
    }

    public static void open(ServerPlayer player) {
        if (player == null) {
            return;
        }
        SimState state = new SimState();
        rollChoices(state);

        SimpleContainer container = new SimpleContainer(54);
        render(container, state);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.packSelection.resolve(theme.useResourcePack),
                (slotId, button, clickType) -> handleClick(player, container, state, slotId, button),
                null
        );
    }

    private static void rollChoices(SimState state) {
        try {
            state.currentOptions = DraftPoolManager.rollPack(null, state.captainMode, null);
        } catch (Throwable t) {
            LOGGER.error("[PokeDraft] Test pack simulation roll failed", t);
            state.currentOptions = List.of();
        }
    }

    private static void render(SimpleContainer container, SimState state) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        StudioUiHelper.fillBackground(container, theme);

        container.setItem(SLOT_MODE_TOGGLE, theme.buildIcon(
                state.captainMode ? theme.captainCapsule : theme.activeStandardCapsule,
                Component.literal(state.captainMode ? "§6§lMode: Captain Pack" : "§b§lMode: Standard Pack"),
                List.of(
                        Component.literal("§7Dry-run pack simulator."),
                        Component.literal("§7Currently rolling from: " + (state.captainMode ? "§6Captain Pool" : "§bStandard Pool")),
                        Component.literal(" "),
                        Component.literal("§eClick to toggle Captain / Standard & re-roll")
                ),
                state.captainMode,
                false
        ));

        int captainCount = safePoolSize(true);
        int standardCount = safePoolSize(false);
        int activeFloor = state.captainMode ? ConfigManager.captainMinBst : ConfigManager.standardMinBst;
        int activePoolCount = state.captainMode ? captainCount : standardCount;

        container.setItem(SLOT_POOL_STATS, theme.buildIcon(
                theme.statusClock,
                Component.literal("§b§lPool Diagnostics"),
                List.of(
                        Component.literal("§7Draft Pool Mode: §e" + ConfigManager.formatDraftPoolModeLabel(ConfigManager.draftPoolMode)),
                        Component.literal("§7Custom Vault Sets: §b" + DraftPoolManager.getTotalCustomLoadoutCount() + " entries"),
                        Component.literal("§7Active Pool Size: §f" + activePoolCount + " species"),
                        Component.literal("§7Active BST Floor: §e" + activeFloor),
                        Component.literal("§7Captain / Standard Pools: §6" + captainCount + " §8/ §b" + standardCount),
                        Component.literal("§7Whitelist / Blacklist: §b" + ConfigManager.captainWhitelist.size()
                                + " §8/ §c" + ConfigManager.speciesBlacklist.size())
                ),
                false,
                true
        ));

        for (int col = 0; col < 3 && col < state.currentOptions.size(); col++) {
            DraftOption option = state.currentOptions.get(col);
            DraftTier tier = option.getBaseTier();
            String color = GuiThemeConfig.tierLegacyColor(tier);
            String tierName = GuiThemeConfig.tierDisplayName(tier);
            boolean hasCurated = ConfigManager.getLoadout(tier, option.getSpeciesName()) != null;

            container.setItem(CREST_SLOTS[col], theme.buildIcon(
                    theme.getTierIcon(tier),
                    Component.literal(color + "§l" + tierName + " Tier Roll"),
                    List.of(
                            Component.literal("§7Species: §f" + option.getSpeciesName()),
                            Component.literal("§7Generation: §bGen " + option.getGeneration()),
                            Component.literal("§7Source: " + (hasCurated ? "§aCurated Loadout JSON" : "§7Procedural Tier Preset"))
                    ),
                    tier == DraftTier.APEX,
                    false
            ));

            ItemStack sprite = PixelmonCompat.getOptionPreviewSprite(option);
            if (sprite.isEmpty()) {
                sprite = StudioUiHelper.socketItemButton(theme, "minecraft:paper", "§f" + option.getSpeciesName(), List.of(), false);
            }

            boolean isShiny = PixelmonCompat.isOptionPreviewShiny(option);
            List<Component> lore = buildPreviewLore(option, hasCurated);
            container.setItem(SPRITE_SLOTS[col], theme.applyTooltip(
                    sprite,
                    Component.literal(color + "[" + tierName + "] §f" + option.getSpeciesName()
                            + (isShiny ? " §b★" : "")),
                    lore,
                    isShiny
            ));

            container.setItem(ACTION_SLOTS[col], theme.buildIcon(
                    theme.getTierGlassPaneSpec(tier),
                    Component.literal("§e§lChoice #" + (col + 1) + ": §f" + option.getSpeciesName()),
                    List.of(
                            Component.literal("§aLeft-Click: §7Print detailed stats to chat"),
                            Component.literal("§bRight-Click: §7Roll new 3-choice pack")
                    ),
                    false,
                    true
            ));
        }

        container.setItem(SLOT_BACK, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:arrow",
                "§e§lBack to Studio Hub",
                List.of("§7Return to Draft Studio Admin Hub."),
                false
        ));

        container.setItem(SLOT_ROLL_NEW, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:emerald",
                "§a§lRoll New 3-Choice Pack",
                List.of(
                        "§7Generates 3 fresh simulated draft picks",
                        "§7without modifying any player or match.",
                        " ",
                        "§eClick to re-roll"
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

    private static List<Component> buildPreviewLore(DraftOption option, boolean hasCurated) {
        List<Component> lore = new ArrayList<>();
        int bst = option.getPreviewPokemon() != null
                ? PixelmonCompat.getPokemonBaseStatTotal(option.getPreviewPokemon())
                : PixelmonCompat.getSpeciesBaseStatTotal(option.getSpeciesName(), null);
        lore.add(Component.literal("§7Types: §f" + String.join(" / ", option.getTypes())));
        lore.add(Component.literal("§7BST: " + (bst > 0 ? "§e" + bst : "§8Unknown")));
        lore.add(Component.literal("§7Source: " + (hasCurated ? "§aCurated Loadout" : "§7Auto Preset")));
        lore.add(Component.literal("§7Ability: §b" + PixelmonCompat.getOptionAbilityName(option)));
        lore.add(Component.literal("§7Nature: §b" + PixelmonCompat.getOptionNatureName(option)));
        lore.add(Component.literal("§7Held Item: §b" + PixelmonCompat.getOptionHeldItemName(option)));
        lore.add(Component.literal("§7IVs: §f" + PixelmonCompat.getOptionIvSummary(option)));
        lore.add(Component.literal("§7EVs: §f" + PixelmonCompat.getOptionEvSummary(option)));
        lore.add(Component.literal("§7Shiny: " + (PixelmonCompat.isOptionPreviewShiny(option) ? "§bYes ★" : "§7No")));
        lore.add(Component.literal(" "));
        lore.add(Component.literal("§eMoves:"));
        for (String move : PixelmonCompat.getOptionMoveNames(option)) {
            lore.add(Component.literal("§7- §a" + move));
        }
        return lore;
    }

    private static void handleClick(
            ServerPlayer player,
            SimpleContainer container,
            SimState state,
            int slotId,
            int button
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
        if (slotId == SLOT_MODE_TOGGLE) {
            state.captainMode = !state.captainMode;
            rollChoices(state);
            StudioUiHelper.playConfirm(player);
            render(container, state);
            SafeContainerMenu.refresh(player);
            return;
        }
        if (slotId == SLOT_ROLL_NEW) {
            rollChoices(state);
            StudioUiHelper.playConfirm(player);
            render(container, state);
            SafeContainerMenu.refresh(player);
            return;
        }

        for (int col = 0; col < 3 && col < state.currentOptions.size(); col++) {
            if (slotId == ACTION_SLOTS[col] || slotId == SPRITE_SLOTS[col] || slotId == CREST_SLOTS[col]) {
                if (button == 1) {
                    rollChoices(state);
                    StudioUiHelper.playConfirm(player);
                    render(container, state);
                    SafeContainerMenu.refresh(player);
                } else {
                    inspectChoiceToChat(player, col, state.currentOptions.get(col));
                    StudioUiHelper.playClick(player);
                }
                return;
            }
        }
    }

    private static void inspectChoiceToChat(ServerPlayer player, int col, DraftOption option) {
        String tierName = GuiThemeConfig.tierDisplayName(option.getBaseTier());
        String color = GuiThemeConfig.tierLegacyColor(option.getBaseTier());
        player.sendSystemMessage(Component.literal("§6[Test Pack #" + (col + 1) + "] " + color + "[" + tierName + "] §f" + option.getSpeciesName()));
        player.sendSystemMessage(Component.literal("§7  Ability: §b" + PixelmonCompat.getOptionAbilityName(option)
                + " §7| Nature: §b" + PixelmonCompat.getOptionNatureName(option)
                + " §7| Item: §b" + PixelmonCompat.getOptionHeldItemName(option)));
        player.sendSystemMessage(Component.literal("§7  IVs: §f" + PixelmonCompat.getOptionIvSummary(option)
                + " §7| EVs: §f" + PixelmonCompat.getOptionEvSummary(option)));
        player.sendSystemMessage(Component.literal("§7  Moves: §a" + String.join(", ", PixelmonCompat.getOptionMoveNames(option))));
    }

    private static int safePoolSize(boolean captain) {
        try {
            return captain ? DraftPoolManager.getCaptainPool().size() : DraftPoolManager.getStandardPool().size();
        } catch (Throwable t) {
            LOGGER.error("[PokeDraft] Failed to read draft pool size for Test Pack Simulator", t);
            return 0;
        }
    }
}
