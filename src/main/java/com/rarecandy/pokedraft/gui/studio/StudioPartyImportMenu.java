package com.rarecandy.pokedraft.gui.studio;

import com.mojang.logging.LogUtils;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.LoadoutRepository;
import com.rarecandy.pokedraft.draft.DraftPoolManager;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class StudioPartyImportMenu {

    private static final Logger LOGGER = LogUtils.getLogger();

    public enum ImportTargetType {
        TIER_ROSTER,
        CAPTAIN_WHITELIST,
        SPECIES_BLACKLIST
    }

    private static final int[] PARTY_DISPLAY_SLOTS = {20, 21, 22, 23, 24, 25};
    private static final int SLOT_TARGET_INFO = 0;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_CLOSE = 53;

    private StudioPartyImportMenu() {
    }

    public static void openForTier(ServerPlayer player, DraftTier tier) {
        open(player, ImportTargetType.TIER_ROSTER, tier != null ? tier : DraftTier.IRON);
    }

    public static void openForList(ServerPlayer player, StudioSpeciesListMenu.ListType listType) {
        ImportTargetType target = listType == StudioSpeciesListMenu.ListType.BLACKLIST
                ? ImportTargetType.SPECIES_BLACKLIST
                : ImportTargetType.CAPTAIN_WHITELIST;
        open(player, target, null);
    }

    private static void open(ServerPlayer player, ImportTargetType targetType, DraftTier targetTier) {
        if (player == null) {
            return;
        }
        SimpleContainer container = new SimpleContainer(54);
        render(player, container, targetType, targetTier);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.studioBrowserTitle.resolve(theme.useResourcePack),
                (slotId, button, clickType) -> handleClick(player, slotId, targetType, targetTier),
                null
        );
    }

    private static void render(
            ServerPlayer player,
            SimpleContainer container,
            ImportTargetType targetType,
            DraftTier targetTier
    ) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        StudioUiHelper.fillBackground(container, theme);

        String destinationLabel = describeDestination(targetType, targetTier);
        if (targetType == ImportTargetType.TIER_ROSTER) {
            container.setItem(SLOT_TARGET_INFO, theme.buildIcon(
                    theme.getTierIcon(targetTier),
                    Component.literal("§a§l1-Click Party Importer"),
                    List.of(
                            Component.literal("§7Destination: " + destinationLabel),
                            Component.literal("§7Click any occupied party slot below"),
                            Component.literal("§7to save its exact Pixelmon build.")
                    ),
                    true,
                    false
            ));
        } else {
            container.setItem(SLOT_TARGET_INFO, StudioUiHelper.socketItemButton(
                    theme,
                    targetType == ImportTargetType.SPECIES_BLACKLIST ? "minecraft:barrier" : "minecraft:name_tag",
                    "§a§l1-Click Party Importer",
                    List.of(
                            "§7Destination: " + destinationLabel,
                            "§7Click any occupied party slot below",
                            "§7to add its species to the list."
                    ),
                    true
            ));
        }

        for (int partySlot = 0; partySlot < 6; partySlot++) {
            int guiSlot = PARTY_DISPLAY_SLOTS[partySlot];
            Optional<LoadoutRepository.LoadoutEntry> extracted = PixelmonCompat.extractLoadoutFromPartySlot(player, partySlot);
            if (extracted.isEmpty()) {
                container.setItem(guiSlot, StudioUiHelper.socketItemButton(
                        theme,
                        "minecraft:light_gray_stained_glass_pane",
                        "§8Party Slot #" + (partySlot + 1) + " §7(Empty)",
                        List.of(
                                "§7No Pokemon in this party slot.",
                                "§8Put a Pokemon in Slot " + (partySlot + 1) + " to import it."
                        ),
                        false
                ));
                continue;
            }

            LoadoutRepository.LoadoutEntry entry = extracted.get();
            ItemStack sprite = PixelmonCompat.createSpeciesSprite(entry.species, entry.form, entry.shiny);
            if (sprite.isEmpty()) {
                sprite = StudioUiHelper.socketItemButton(theme, "minecraft:paper", "§f" + entry.species, List.of(), false);
            }
            String actionHint = targetType == ImportTargetType.TIER_ROSTER
                    ? "§eClick to import build into " + GuiThemeConfig.tierDisplayName(targetTier) + " Tier"
                    : "§eClick to add §f" + entry.species.toLowerCase(Locale.ROOT) + " §eto " + destinationLabel;

            List<Component> lore = StudioUiHelper.buildLoadoutLore(
                    entry,
                    targetType == ImportTargetType.TIER_ROSTER ? targetTier : null,
                    List.of(actionHint)
            );
            container.setItem(guiSlot, theme.applyTooltip(
                    sprite,
                    Component.literal("§aSlot #" + (partySlot + 1) + ": §f" + entry.species),
                    lore,
                    entry.shiny
            ));
        }

        container.setItem(SLOT_BACK, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:arrow",
                "§e§lBack",
                List.of("§7Return to previous menu."),
                false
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
            int slotId,
            ImportTargetType targetType,
            DraftTier targetTier
    ) {
        if (slotId == SLOT_BACK) {
            StudioUiHelper.playClick(player);
            returnToCaller(player, targetType, targetTier, null);
            return;
        }
        if (slotId == SLOT_CLOSE) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.closeMenu(player);
            return;
        }

        int partySlot = -1;
        for (int i = 0; i < PARTY_DISPLAY_SLOTS.length; i++) {
            if (PARTY_DISPLAY_SLOTS[i] == slotId) {
                partySlot = i;
                break;
            }
        }
        if (partySlot < 0) {
            return;
        }

        Optional<LoadoutRepository.LoadoutEntry> extracted = PixelmonCompat.extractLoadoutFromPartySlot(player, partySlot);
        if (extracted.isEmpty()) {
            StudioUiHelper.playError(player);
            return;
        }

        LoadoutRepository.LoadoutEntry entry = extracted.get();
        if (targetType == ImportTargetType.TIER_ROSTER) {
            String savedKey = LoadoutRepository.getDefault().putEntry(targetTier, null, entry);
            StudioUiHelper.playSuccess(player);
            player.sendSystemMessage(Component.literal("§a[Draft Studio] Imported §e" + savedKey
                    + " §afrom Party Slot #" + (partySlot + 1)
                    + " into §f" + GuiThemeConfig.tierDisplayName(targetTier) + " Tier."));
            StudioUiHelper.switchTo(player, () -> StudioTierBrowserMenu.open(player, targetTier, savedKey));
            return;
        }

        String normalized = entry.species.trim().toLowerCase(Locale.ROOT);
        List<String> list = targetType == ImportTargetType.SPECIES_BLACKLIST
                ? ConfigManager.speciesBlacklist
                : ConfigManager.captainWhitelist;
        boolean exists = containsIgnoreCase(list, normalized);
        if (exists) {
            StudioUiHelper.playError(player);
            player.sendSystemMessage(Component.literal("§e[Draft Studio] §f" + normalized
                    + " §eis already in " + describeDestination(targetType, targetTier) + "."));
        } else {
            list.add(normalized);
            ConfigManager.save();
            DraftPoolManager.invalidateCache();
            try {
                DraftPoolManager.rebuildPools();
            } catch (Throwable t) {
                LOGGER.error("[PokeDraft] Failed to rebuild draft pools during party import", t);
                player.sendSystemMessage(Component.literal("§c[Draft Studio] Pool rebuild error: " + SafeContainerMenu.describeError(t)));
            }
            StudioUiHelper.playSuccess(player);
            player.sendSystemMessage(Component.literal("§a[Draft Studio] Added §e" + normalized
                    + " §ato " + describeDestination(targetType, targetTier) + "."));
        }

        StudioSpeciesListMenu.ListType listType = targetType == ImportTargetType.SPECIES_BLACKLIST
                ? StudioSpeciesListMenu.ListType.BLACKLIST
                : StudioSpeciesListMenu.ListType.WHITELIST;
        StudioUiHelper.switchTo(player, () -> StudioSpeciesListMenu.open(player, listType));
    }

    private static void returnToCaller(
            ServerPlayer player,
            ImportTargetType targetType,
            DraftTier targetTier,
            String focusKey
    ) {
        if (targetType == ImportTargetType.TIER_ROSTER) {
            StudioUiHelper.switchTo(player, () -> StudioTierBrowserMenu.open(player, targetTier, focusKey));
        } else {
            StudioSpeciesListMenu.ListType listType = targetType == ImportTargetType.SPECIES_BLACKLIST
                    ? StudioSpeciesListMenu.ListType.BLACKLIST
                    : StudioSpeciesListMenu.ListType.WHITELIST;
            StudioUiHelper.switchTo(player, () -> StudioSpeciesListMenu.open(player, listType));
        }
    }

    private static String describeDestination(ImportTargetType targetType, DraftTier targetTier) {
        return switch (targetType) {
            case TIER_ROSTER -> GuiThemeConfig.tierLegacyColor(targetTier) + GuiThemeConfig.tierDisplayName(targetTier) + " Tier";
            case CAPTAIN_WHITELIST -> "§bCaptain Whitelist";
            case SPECIES_BLACKLIST -> "§cSpecies Blacklist";
        };
    }

    private static boolean containsIgnoreCase(List<String> list, String value) {
        for (String s : list) {
            if (s != null && s.trim().equalsIgnoreCase(value)) {
                return true;
            }
        }
        return false;
    }
}
