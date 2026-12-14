package com.rarecandy.pokedraft.gui.studio;

import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.LoadoutRepository;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import com.rarecandy.pokedraft.gui.StudioChatInputManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class StudioTierBrowserMenu {

    public enum SortMode {
        NAME_AZ("Name A-Z"),
        WEIGHT_DESC("Weight High-Low"),
        CAPTAIN_FIRST("Captain First");

        private final String label;

        SortMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public SortMode next() {
            SortMode[] values = values();
            return values[(ordinal() + 1) % values.length];
        }
    }

    private static final class ViewState {
        DraftTier tier;
        String filter = "";
        SortMode sortMode = SortMode.NAME_AZ;
        int page = 0;

        ViewState(DraftTier tier) {
            this.tier = tier;
        }
    }

    private static final int PAGE_SIZE = StudioUiHelper.ROSTER_GRID_SLOTS.length;
    private static final int SLOT_TIER_BADGE = 0;
    private static final int SLOT_SEARCH = 2;
    private static final int SLOT_SORT = 4;
    private static final int SLOT_PARTY_IMPORT = 6;
    private static final int SLOT_QUICK_ADD = 8;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_PREV = 48;
    private static final int SLOT_PAGE_INFO = 49;
    private static final int SLOT_NEXT = 50;
    private static final int SLOT_CLOSE = 53;

    private static final Map<UUID, ViewState> VIEW_STATES = new ConcurrentHashMap<>();

    private StudioTierBrowserMenu() {
    }

    public static void open(ServerPlayer player, DraftTier tier) {
        open(player, tier, null, false);
    }

    public static void open(ServerPlayer player, DraftTier tier, String focusKey) {
        open(player, tier, focusKey, false);
    }

    public static void openPreservingState(ServerPlayer player, DraftTier tier, String focusKey) {
        open(player, tier, focusKey, true);
    }

    private static void open(ServerPlayer player, DraftTier tier, String focusKey, boolean preserveState) {
        if (player == null) {
            return;
        }
        DraftTier resolvedTier = tier != null ? tier : DraftTier.IRON;
        UUID uuid = player.getUUID();
        ViewState state = preserveState ? VIEW_STATES.get(uuid) : null;
        if (state == null || state.tier != resolvedTier) {
            state = new ViewState(resolvedTier);
            VIEW_STATES.put(uuid, state);
        }

        List<Map.Entry<String, LoadoutRepository.LoadoutEntry>> entries = collectEntries(state);
        if (focusKey != null && !focusKey.isEmpty()) {
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).getKey().equalsIgnoreCase(focusKey)) {
                    state.page = i / PAGE_SIZE;
                    break;
                }
            }
        }

        SimpleContainer container = new SimpleContainer(54);
        render(container, state, entries);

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

    private static List<Map.Entry<String, LoadoutRepository.LoadoutEntry>> collectEntries(ViewState state) {
        Map<String, LoadoutRepository.LoadoutEntry> raw = LoadoutRepository.getDefault().getEntries(state.tier);
        String filterLower = state.filter != null ? state.filter.trim().toLowerCase(Locale.ROOT) : "";

        List<Map.Entry<String, LoadoutRepository.LoadoutEntry>> filtered = new ArrayList<>();
        for (Map.Entry<String, LoadoutRepository.LoadoutEntry> item : raw.entrySet()) {
            if (matchesFilter(item.getKey(), item.getValue(), filterLower)) {
                filtered.add(item);
            }
        }

        Comparator<Map.Entry<String, LoadoutRepository.LoadoutEntry>> byName =
                Comparator.comparing(e -> e.getValue().species + "|" + e.getKey(), String.CASE_INSENSITIVE_ORDER);

        switch (state.sortMode) {
            case WEIGHT_DESC -> filtered.sort(
                    Comparator.<Map.Entry<String, LoadoutRepository.LoadoutEntry>>comparingDouble(e -> e.getValue().weight)
                            .reversed()
                            .thenComparing(byName)
            );
            case CAPTAIN_FIRST -> filtered.sort(
                    Comparator.<Map.Entry<String, LoadoutRepository.LoadoutEntry>, Boolean>comparing(e -> !e.getValue().captainOnly)
                            .thenComparing(byName)
            );
            case NAME_AZ -> filtered.sort(byName);
        }
        return filtered;
    }

    private static boolean matchesFilter(String key, LoadoutRepository.LoadoutEntry entry, String filterLower) {
        if (filterLower.isEmpty()) {
            return true;
        }
        if (key != null && key.toLowerCase(Locale.ROOT).contains(filterLower)) {
            return true;
        }
        if (entry.species != null && entry.species.toLowerCase(Locale.ROOT).contains(filterLower)) {
            return true;
        }
        if (entry.ability != null && entry.ability.toLowerCase(Locale.ROOT).contains(filterLower)) {
            return true;
        }
        if (entry.form != null && entry.form.toLowerCase(Locale.ROOT).contains(filterLower)) {
            return true;
        }
        if (entry.moves != null) {
            for (String move : entry.moves) {
                if (move != null && move.toLowerCase(Locale.ROOT).contains(filterLower)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void render(
            SimpleContainer container,
            ViewState state,
            List<Map.Entry<String, LoadoutRepository.LoadoutEntry>> entries
    ) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        StudioUiHelper.fillBackground(container, theme);

        int totalSets = LoadoutRepository.getDefault().getEntries(state.tier).size();
        String tierName = GuiThemeConfig.tierDisplayName(state.tier);
        String tierColor = GuiThemeConfig.tierLegacyColor(state.tier);
        String activeFilterLabel = (state.filter == null || state.filter.isEmpty()) ? "None" : state.filter;

        container.setItem(SLOT_TIER_BADGE, theme.buildIcon(
                theme.getTierIcon(state.tier),
                Component.literal(tierColor + "§l" + tierName + " Tier Roster"),
                List.of(
                        Component.literal("§7Total Curated Sets: §f" + totalSets),
                        Component.literal("§7Tier BST Range: §b" + ConfigManager.formatTierBstRange(state.tier)),
                        Component.literal("§7Filtered Matches: §b" + entries.size()),
                        Component.literal("§7Active Filter: §e" + activeFilterLabel)
                ),
                state.tier == DraftTier.APEX,
                false
        ));

        container.setItem(SLOT_SEARCH, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:spyglass",
                "§b§lSearch / Filter Roster",
                List.of(
                        "§7Current Filter: §e" + activeFilterLabel,
                        "§7Matches species, form, ability, or moves.",
                        " ",
                        "§eLeft-Click: §7Enter search query",
                        "§cRight-Click: §7Clear filter"
                ),
                !activeFilterLabel.equals("None")
        ));

        container.setItem(SLOT_SORT, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:hopper",
                "§6§lSort: §f" + state.sortMode.getLabel(),
                List.of(
                        "§7Cycles through:",
                        "§8- Name A-Z",
                        "§8- Weight High-Low",
                        "§8- Captain First",
                        " ",
                        "§eClick to cycle sort order"
                ),
                false
        ));

        container.setItem(SLOT_PARTY_IMPORT, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:ender_chest",
                "§a§l1-Click Party Importer",
                List.of(
                        "§7Import a competitive build straight from",
                        "§7your current Pixelmon party into " + tierName + ".",
                        " ",
                        "§eClick to open Party Importer"
                ),
                true
        ));

        container.setItem(SLOT_QUICK_ADD, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:emerald",
                "§a§lQuick-Add Species",
                List.of(
                        "§7Type a Pixelmon species name to generate",
                        "§7a starter set in " + tierName + " Tier.",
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
            int entryIdx = startIdx + i;
            if (entryIdx >= entries.size()) {
                container.setItem(gridSlot, ItemStack.EMPTY);
                continue;
            }
            Map.Entry<String, LoadoutRepository.LoadoutEntry> pair = entries.get(entryIdx);
            String key = pair.getKey();
            LoadoutRepository.LoadoutEntry entry = pair.getValue();

            ItemStack sprite = PixelmonCompat.createSpeciesSprite(entry.species, entry.form, entry.shiny);
            if (sprite.isEmpty()) {
                sprite = StudioUiHelper.socketItemButton(theme, "minecraft:paper", "§f" + entry.species, List.of(), false);
            }
            String title = (entry.captainOnly ? "§6★ " : "")
                    + tierColor + entry.species
                    + (!key.equalsIgnoreCase(entry.species) ? " §8[" + key + "]" : "");

            List<Component> lore = StudioUiHelper.buildLoadoutLore(entry, state.tier, List.of(
                    "§eLeft-Click: §7Edit Set §8(Visual Inspector)",
                    "§bRight-Click: §7Clone Entry",
                    "§cShift+Right-Click: §7Delete Entry"
            ));
            container.setItem(gridSlot, theme.applyTooltip(sprite, Component.literal(title), lore, entry.shiny || entry.captainOnly));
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
                List.of(
                        "§7Showing §f" + Math.min(PAGE_SIZE, Math.max(0, entries.size() - startIdx))
                                + " §7of §f" + entries.size() + " §7sets."
                ),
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
                reRender(player, container, state);
            } else {
                StudioUiHelper.playClick(player);
                StudioChatInputManager.requestInput(
                        player,
                        "Enter a species, move, ability, or form to filter the " + GuiThemeConfig.tierDisplayName(state.tier) + " roster:",
                        query -> {
                            state.filter = query;
                            state.page = 0;
                            StudioUiHelper.switchTo(player, () -> openPreservingState(player, state.tier, null));
                        },
                        () -> StudioUiHelper.switchTo(player, () -> openPreservingState(player, state.tier, null))
                );
            }
            return;
        }
        if (slotId == SLOT_SORT) {
            state.sortMode = state.sortMode.next();
            state.page = 0;
            StudioUiHelper.playClick(player);
            reRender(player, container, state);
            return;
        }
        if (slotId == SLOT_PARTY_IMPORT) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioPartyImportMenu.openForTier(player, state.tier));
            return;
        }
        if (slotId == SLOT_QUICK_ADD) {
            StudioUiHelper.playClick(player);
            StudioChatInputManager.requestInput(
                    player,
                    "Type the Pixelmon species name to quick-add into " + GuiThemeConfig.tierDisplayName(state.tier) + " Tier:",
                    input -> {
                        if (!PixelmonCompat.isValidSpecies(input)) {
                            StudioUiHelper.playError(player);
                            player.sendSystemMessage(Component.literal("§c[Draft Studio] Unknown Pixelmon species: \"" + input + "\"."));
                            StudioUiHelper.switchTo(player, () -> openPreservingState(player, state.tier, null));
                            return;
                        }
                        Optional<LoadoutRepository.LoadoutEntry> created = PixelmonCompat.createDefaultLoadoutEntry(input);
                        if (created.isEmpty()) {
                            StudioUiHelper.playError(player);
                            player.sendSystemMessage(Component.literal("§c[Draft Studio] Failed to construct starter set for \"" + input + "\"."));
                            StudioUiHelper.switchTo(player, () -> openPreservingState(player, state.tier, null));
                            return;
                        }
                        String savedKey = LoadoutRepository.getDefault().putEntry(state.tier, null, created.get());
                        state.filter = "";
                        StudioUiHelper.playSuccess(player);
                        player.sendSystemMessage(Component.literal("§a[Draft Studio] Added starter loadout §e" + savedKey
                                + " §ato §f" + GuiThemeConfig.tierDisplayName(state.tier) + " §aTier."));
                        StudioUiHelper.switchTo(player, () -> openPreservingState(player, state.tier, savedKey));
                    },
                    () -> StudioUiHelper.switchTo(player, () -> openPreservingState(player, state.tier, null))
            );
            return;
        }
        if (slotId == SLOT_PREV) {
            if (state.page > 0) {
                state.page--;
                StudioUiHelper.playClick(player);
                reRender(player, container, state);
            }
            return;
        }
        if (slotId == SLOT_NEXT) {
            List<Map.Entry<String, LoadoutRepository.LoadoutEntry>> entries = collectEntries(state);
            int totalPages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
            if (state.page + 1 < totalPages) {
                state.page++;
                StudioUiHelper.playClick(player);
                reRender(player, container, state);
            }
            return;
        }

        int gridIndex = -1;
        for (int i = 0; i < StudioUiHelper.ROSTER_GRID_SLOTS.length; i++) {
            if (StudioUiHelper.ROSTER_GRID_SLOTS[i] == slotId) {
                gridIndex = i;
                break;
            }
        }
        if (gridIndex < 0) {
            return;
        }

        List<Map.Entry<String, LoadoutRepository.LoadoutEntry>> entries = collectEntries(state);
        int entryIndex = state.page * PAGE_SIZE + gridIndex;
        if (entryIndex < 0 || entryIndex >= entries.size()) {
            return;
        }
        Map.Entry<String, LoadoutRepository.LoadoutEntry> target = entries.get(entryIndex);
        String key = target.getKey();
        LoadoutRepository.LoadoutEntry entry = target.getValue();

        if (clickType == ClickType.QUICK_MOVE && button == 1) {
            if (LoadoutRepository.getDefault().deleteEntry(state.tier, key)) {
                StudioUiHelper.playConfirm(player);
                player.sendSystemMessage(Component.literal("§c[Draft Studio] Deleted §e" + key
                        + " §cfrom " + GuiThemeConfig.tierDisplayName(state.tier) + " Tier."));
                reRender(player, container, state);
            }
        } else if (button == 1) {
            Optional<String> clonedKey = LoadoutRepository.getDefault().cloneEntry(state.tier, key, null);
            if (clonedKey.isPresent()) {
                StudioUiHelper.playConfirm(player);
                player.sendSystemMessage(Component.literal("§b[Draft Studio] Cloned §e" + key + " §bas §f" + clonedKey.get() + "§b."));
                reRender(player, container, state);
            }
        } else if (button == 0) {
            StudioUiHelper.playClick(player);
            openEntryEditor(player, state.tier, entryIndex, key, entry);
        }
    }

    private static void reRender(ServerPlayer player, SimpleContainer container, ViewState state) {
        List<Map.Entry<String, LoadoutRepository.LoadoutEntry>> entries = collectEntries(state);
        render(container, state, entries);
        SafeContainerMenu.refresh(player);
    }

    public static void openEntryEditor(
            ServerPlayer player,
            DraftTier tier,
            int entryIndex
    ) {
        if (player == null) {
            return;
        }
        DraftTier resolvedTier = tier != null ? tier : DraftTier.IRON;
        List<Map.Entry<String, LoadoutRepository.LoadoutEntry>> entries =
                new ArrayList<>(LoadoutRepository.getDefault().getEntries(resolvedTier).entrySet());
        if (entryIndex >= 0 && entryIndex < entries.size()) {
            Map.Entry<String, LoadoutRepository.LoadoutEntry> target = entries.get(entryIndex);
            openEntryEditor(player, resolvedTier, entryIndex, target.getKey(), target.getValue());
        }
    }

    public static void openEntryEditor(
            ServerPlayer player,
            DraftTier tier,
            int entryIndex,
            String entryKey,
            LoadoutRepository.LoadoutEntry entry
    ) {
        if (player == null || entry == null) {
            return;
        }
        StudioUiHelper.switchTo(player, () -> StudioSetInspectorMenu.open(player, tier, entryIndex, entryKey, entry));
    }
}
