package com.rarecandy.pokedraft.gui.studio;

import com.mojang.logging.LogUtils;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.draft.DraftPoolManager;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import com.rarecandy.pokedraft.gui.StudioChatInputManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class StudioSpeciesListMenu {

    private static final Logger LOGGER = LogUtils.getLogger();

    public enum ListType {
        WHITELIST("Captain Whitelist", "§b", "minecraft:name_tag"),
        BLACKLIST("Species Blacklist", "§c", "minecraft:barrier");

        private final String displayName;
        private final String colorCode;
        private final String iconId;

        ListType(String displayName, String colorCode, String iconId) {
            this.displayName = displayName;
            this.colorCode = colorCode;
            this.iconId = iconId;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getColorCode() {
            return colorCode;
        }

        public String getIconId() {
            return iconId;
        }
    }

    private static final class ViewState {
        ListType listType;
        String filter = "";
        int page = 0;

        ViewState(ListType listType) {
            this.listType = listType;
        }
    }

    private static final int PAGE_SIZE = StudioUiHelper.ROSTER_GRID_SLOTS.length;
    private static final int SLOT_LIST_BADGE = 0;
    private static final int SLOT_SEARCH = 2;
    private static final int SLOT_PARTY_IMPORT = 6;
    private static final int SLOT_ADD_SPECIES = 8;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_PREV = 48;
    private static final int SLOT_PAGE_INFO = 49;
    private static final int SLOT_NEXT = 50;
    private static final int SLOT_CLOSE = 53;

    private static final Map<UUID, ViewState> VIEW_STATES = new ConcurrentHashMap<>();

    private StudioSpeciesListMenu() {
    }

    public static void openWhitelist(ServerPlayer player) {
        open(player, ListType.WHITELIST, false);
    }

    public static void openBlacklist(ServerPlayer player) {
        open(player, ListType.BLACKLIST, false);
    }

    public static void open(ServerPlayer player, ListType listType) {
        open(player, listType, false);
    }

    private static void open(ServerPlayer player, ListType listType, boolean preserveState) {
        if (player == null) {
            return;
        }
        ListType resolved = listType != null ? listType : ListType.WHITELIST;
        UUID uuid = player.getUUID();
        ViewState state = preserveState ? VIEW_STATES.get(uuid) : null;
        if (state == null || state.listType != resolved) {
            state = new ViewState(resolved);
            VIEW_STATES.put(uuid, state);
        }

        SimpleContainer container = new SimpleContainer(54);
        render(container, state);

        final ViewState activeState = state;
        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.studioBrowserTitle.resolve(theme.useResourcePack),
                (slotId, button, clickType) -> handleClick(player, container, activeState, slotId, button, clickType),
                null
        );
    }

    private static List<String> getBackingList(ListType listType) {
        return listType == ListType.BLACKLIST
                ? ConfigManager.speciesBlacklist
                : ConfigManager.captainWhitelist;
    }

    private static List<String> collectFiltered(ViewState state) {
        String filterLower = state.filter != null ? state.filter.trim().toLowerCase(Locale.ROOT) : "";
        List<String> out = new ArrayList<>();
        for (String item : getBackingList(state.listType)) {
            if (item == null || item.trim().isEmpty()) {
                continue;
            }
            String clean = item.trim();
            if (filterLower.isEmpty() || clean.toLowerCase(Locale.ROOT).contains(filterLower)) {
                out.add(clean);
            }
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    private static void render(SimpleContainer container, ViewState state) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        StudioUiHelper.fillBackground(container, theme);

        List<String> backing = getBackingList(state.listType);
        List<String> entries = collectFiltered(state);
        String activeFilter = (state.filter == null || state.filter.isEmpty()) ? "None" : state.filter;

        container.setItem(SLOT_LIST_BADGE, StudioUiHelper.socketItemButton(
                theme,
                state.listType.getIconId(),
                state.listType.getColorCode() + "§l" + state.listType.getDisplayName(),
                List.of(
                        "§7Total Species: §f" + backing.size(),
                        "§7Filtered Matches: §b" + entries.size(),
                        "§7Active Filter: §e" + activeFilter
                ),
                false
        ));

        container.setItem(SLOT_SEARCH, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:spyglass",
                "§b§lSearch / Filter",
                List.of(
                        "§7Current Filter: §e" + activeFilter,
                        " ",
                        "§eLeft-Click: §7Enter search query",
                        "§cRight-Click: §7Clear filter"
                ),
                !activeFilter.equals("None")
        ));

        container.setItem(SLOT_PARTY_IMPORT, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:ender_chest",
                "§a§lImport from Your Party",
                List.of(
                        "§7Pick a Pokemon from your current",
                        "§7party to add its species here.",
                        " ",
                        "§eClick to open Party Importer"
                ),
                true
        ));

        container.setItem(SLOT_ADD_SPECIES, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:emerald",
                "§a§lAdd Species",
                List.of(
                        "§7Type a Pixelmon species name to add",
                        "§7to " + state.listType.getDisplayName() + ".",
                        " ",
                        "§eClick to enter species name"
                ),
                false
        ));

        int totalPages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if (state.page >= totalPages) {
            state.page = totalPages - 1;
        }
        if (state.page < 0) {
            state.page = 0;
        }

        int startIdx = state.page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE; i++) {
            int gridSlot = StudioUiHelper.ROSTER_GRID_SLOTS[i];
            int idx = startIdx + i;
            if (idx >= entries.size()) {
                container.setItem(gridSlot, ItemStack.EMPTY);
                continue;
            }
            String rawSpecies = entries.get(idx);
            ItemStack sprite = PixelmonCompat.createSpeciesSprite(rawSpecies, "", false);
            if (sprite.isEmpty()) {
                sprite = StudioUiHelper.socketItemButton(theme, "minecraft:paper", "§f" + rawSpecies, List.of(), false);
            }
            int bst = PixelmonCompat.getSpeciesBaseStatTotal(rawSpecies);
            List<String> types = PixelmonCompat.getSpeciesTypeNames(rawSpecies);
            String typeLabel = types.isEmpty() ? "Unknown" : String.join(" / ", types);

            List<Component> lore = List.of(
                    Component.literal("§7Config Key: §f" + rawSpecies.toLowerCase(Locale.ROOT)),
                    Component.literal("§7Base Stat Total: §e" + (bst > 0 ? bst : "N/A")),
                    Component.literal("§7Types: §b" + typeLabel),
                    Component.literal(" "),
                    Component.literal("§cShift+Right-Click: §7Remove from list")
            );
            container.setItem(gridSlot, theme.applyTooltip(
                    sprite,
                    Component.literal(state.listType.getColorCode() + rawSpecies),
                    lore,
                    false
            ));
        }

        container.setItem(SLOT_BACK, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:arrow",
                "§e§lBack to Studio Hub",
                List.of("§7Return to Draft Studio Admin Hub."),
                false
        ));

        boolean hasPrev = state.page > 0;
        container.setItem(SLOT_PREV, StudioUiHelper.socketItemButton(
                theme,
                hasPrev ? "minecraft:spectral_arrow" : "minecraft:gray_dye",
                hasPrev ? "§b§lPrevious Page" : "§8Previous Page",
                List.of(hasPrev ? "§7Go to Page " + state.page : "§8Already on first page."),
                hasPrev
        ));

        container.setItem(SLOT_PAGE_INFO, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:book",
                "§e§lPage " + (state.page + 1) + " / " + totalPages,
                List.of("§7Showing §f" + Math.min(PAGE_SIZE, Math.max(0, entries.size() - startIdx)) + " §7of §f" + entries.size()),
                false
        ));

        boolean hasNext = state.page + 1 < totalPages;
        container.setItem(SLOT_NEXT, StudioUiHelper.socketItemButton(
                theme,
                hasNext ? "minecraft:arrow" : "minecraft:gray_dye",
                hasNext ? "§b§lNext Page" : "§8Next Page",
                List.of(hasNext ? "§7Go to Page " + (state.page + 2) : "§8Already on last page."),
                hasNext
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
            ViewState state,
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
        if (slotId == SLOT_SEARCH) {
            if (button == 1) {
                state.filter = "";
                state.page = 0;
                StudioUiHelper.playClick(player);
                render(container, state);
                SafeContainerMenu.refresh(player);
            } else {
                StudioUiHelper.playClick(player);
                StudioChatInputManager.requestInput(
                        player,
                        "Enter species name filter for " + state.listType.getDisplayName() + ":",
                        query -> {
                            state.filter = query;
                            state.page = 0;
                            StudioUiHelper.switchTo(player, () -> open(player, state.listType, true));
                        },
                        () -> StudioUiHelper.switchTo(player, () -> open(player, state.listType, true))
                );
            }
            return;
        }
        if (slotId == SLOT_PARTY_IMPORT) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioPartyImportMenu.openForList(player, state.listType));
            return;
        }
        if (slotId == SLOT_ADD_SPECIES) {
            StudioUiHelper.playClick(player);
            StudioChatInputManager.requestInput(
                    player,
                    "Type the Pixelmon species name to add to " + state.listType.getDisplayName() + ":",
                    input -> {
                        if (!PixelmonCompat.isValidSpecies(input)) {
                            StudioUiHelper.playError(player);
                            player.sendSystemMessage(Component.literal("§c[Draft Studio] Unknown Pixelmon species: \"" + input + "\"."));
                            StudioUiHelper.switchTo(player, () -> open(player, state.listType, true));
                            return;
                        }
                        String canonicalLower = PixelmonCompat.resolveSpecies(input)
                                .map(s -> s.getName().toLowerCase(Locale.ROOT))
                                .orElse(input.trim().toLowerCase(Locale.ROOT));
                        List<String> backing = getBackingList(state.listType);
                        boolean duplicate = backing.stream().anyMatch(s -> s != null && s.trim().equalsIgnoreCase(canonicalLower));
                        if (duplicate) {
                            StudioUiHelper.playError(player);
                            player.sendSystemMessage(Component.literal("§e[Draft Studio] §f" + canonicalLower
                                    + " §eis already in " + state.listType.getDisplayName() + "."));
                        } else {
                            backing.add(canonicalLower);
                            ConfigManager.save();
                            refreshPools();
                            StudioUiHelper.playSuccess(player);
                            player.sendSystemMessage(Component.literal("§a[Draft Studio] Added §e" + canonicalLower
                                    + " §ato " + state.listType.getDisplayName() + "."));
                        }
                        StudioUiHelper.switchTo(player, () -> open(player, state.listType, true));
                    },
                    () -> StudioUiHelper.switchTo(player, () -> open(player, state.listType, true))
            );
            return;
        }
        if (slotId == SLOT_PREV) {
            if (state.page > 0) {
                state.page--;
                StudioUiHelper.playClick(player);
                render(container, state);
                SafeContainerMenu.refresh(player);
            }
            return;
        }
        if (slotId == SLOT_NEXT) {
            int totalPages = Math.max(1, (collectFiltered(state).size() + PAGE_SIZE - 1) / PAGE_SIZE);
            if (state.page + 1 < totalPages) {
                state.page++;
                StudioUiHelper.playClick(player);
                render(container, state);
                SafeContainerMenu.refresh(player);
            }
            return;
        }

        if (clickType == ClickType.QUICK_MOVE && button == 1) {
            int gridIdx = -1;
            for (int i = 0; i < StudioUiHelper.ROSTER_GRID_SLOTS.length; i++) {
                if (StudioUiHelper.ROSTER_GRID_SLOTS[i] == slotId) {
                    gridIdx = i;
                    break;
                }
            }
            if (gridIdx < 0) {
                return;
            }
            List<String> entries = collectFiltered(state);
            int idx = state.page * PAGE_SIZE + gridIdx;
            if (idx < 0 || idx >= entries.size()) {
                return;
            }
            String target = entries.get(idx);
            boolean removed = getBackingList(state.listType).removeIf(s -> s != null && s.trim().equalsIgnoreCase(target));
            if (removed) {
                ConfigManager.save();
                refreshPools();
                StudioUiHelper.playConfirm(player);
                player.sendSystemMessage(Component.literal("§c[Draft Studio] Removed §e" + target
                        + " §cfrom " + state.listType.getDisplayName() + "."));
                render(container, state);
                SafeContainerMenu.refresh(player);
            }
        }
    }

    private static void refreshPools() {
        DraftPoolManager.invalidateCache();
        try {
            DraftPoolManager.rebuildPools();
        } catch (Throwable t) {
            LOGGER.error("[PokeDraft] Failed to rebuild draft pools from species list menu", t);
        }
    }
}
