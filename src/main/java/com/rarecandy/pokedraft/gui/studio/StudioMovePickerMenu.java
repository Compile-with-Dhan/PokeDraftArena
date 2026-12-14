package com.rarecandy.pokedraft.gui.studio;

import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import com.rarecandy.pokedraft.gui.StudioChatInputManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class StudioMovePickerMenu {

    private static final int PAGE_SIZE = StudioUiHelper.ROSTER_GRID_SLOTS.length;
    private static final int SLOT_INFO = 0;
    private static final int SLOT_SEARCH = 2;
    private static final int SLOT_CUSTOM_MOVE = 6;
    private static final int SLOT_CLEAR_MOVE = 8;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_PREV = 48;
    private static final int SLOT_PAGE_INFO = 49;
    private static final int SLOT_NEXT = 50;
    private static final int SLOT_CLOSE = 53;

    private static final class PickerState {
        final StudioSetInspectorMenu.InspectorContext ctx;
        final int moveSlotIndex;
        String filter = "";
        int page = 0;

        PickerState(StudioSetInspectorMenu.InspectorContext ctx, int moveSlotIndex) {
            this.ctx = ctx;
            this.moveSlotIndex = moveSlotIndex;
        }
    }

    private StudioMovePickerMenu() {
    }

    public static void open(
            ServerPlayer player,
            StudioSetInspectorMenu.InspectorContext ctx,
            int moveSlotIndex
    ) {
        if (player == null || ctx == null) {
            return;
        }
        PickerState state = new PickerState(ctx, moveSlotIndex);
        reopen(player, state);
    }

    private static void reopen(ServerPlayer player, PickerState state) {
        SimpleContainer container = new SimpleContainer(54);
        render(container, state);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.studioBrowserTitle.resolve(theme.useResourcePack),
                (slotId, button, clickType) -> handleClick(player, container, state, slotId, button),
                null
        );
    }

    private static List<String> collectFilteredMoves(PickerState state) {
        List<String> learnset = PixelmonCompat.getLegalLearnsetMoves(state.ctx.working.species, state.ctx.working.form);
        String filterLower = state.filter != null ? state.filter.trim().toLowerCase(Locale.ROOT) : "";
        if (filterLower.isEmpty()) {
            return learnset;
        }
        List<String> filtered = new ArrayList<>();
        for (String move : learnset) {
            if (move != null && move.toLowerCase(Locale.ROOT).contains(filterLower)) {
                filtered.add(move);
            }
        }
        return filtered;
    }

    private static void render(SimpleContainer container, PickerState state) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        StudioUiHelper.fillBackground(container, theme);

        List<String> moves = collectFilteredMoves(state);
        String activeFilter = (state.filter == null || state.filter.isEmpty()) ? "None" : state.filter;
        String currentAssigned = state.ctx.moveSlots[state.moveSlotIndex];

        container.setItem(SLOT_INFO, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:enchanted_book",
                "§a§lMove Picker (Slot #" + (state.moveSlotIndex + 1) + ")",
                List.of(
                        "§7Species: §f" + state.ctx.working.species,
                        "§7Current Slot: §e" + (currentAssigned.isEmpty() ? "Empty" : currentAssigned),
                        "§7Matching Legal Moves: §b" + moves.size(),
                        "§7Filter: §e" + activeFilter
                ),
                false
        ));

        container.setItem(SLOT_SEARCH, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:spyglass",
                "§b§lSearch Learnset",
                List.of(
                        "§7Current Filter: §e" + activeFilter,
                        " ",
                        "§eLeft-Click: §7Filter move list",
                        "§cRight-Click: §7Clear filter"
                ),
                !activeFilter.equals("None")
        ));

        container.setItem(SLOT_CUSTOM_MOVE, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:writable_book",
                "§d§lType Custom Move",
                List.of(
                        "§7Enter any Pixelmon attack name",
                        "§7verified against Attack registry.",
                        " ",
                        "§eClick to enter move name"
                ),
                false
        ));

        container.setItem(SLOT_CLEAR_MOVE, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:barrier",
                "§c§lClear Move Slot #" + (state.moveSlotIndex + 1),
                List.of(
                        "§7Empties move slot #" + (state.moveSlotIndex + 1),
                        "§7and returns to Set Inspector."
                ),
                false
        ));

        int totalPages = Math.max(1, (moves.size() + PAGE_SIZE - 1) / PAGE_SIZE);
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
            if (idx >= moves.size()) {
                container.setItem(gridSlot, ItemStack.EMPTY);
                continue;
            }
            String move = moves.get(idx);
            int equippedSlot = findEquippedMoveSlot(state.ctx, move);
            boolean isEquipped = equippedSlot >= 0;
            boolean isThisSlot = equippedSlot == state.moveSlotIndex;

            List<String> lore = new ArrayList<>();
            if (isThisSlot) {
                lore.add("§a★ Currently assigned to Slot #" + (state.moveSlotIndex + 1));
            } else if (isEquipped) {
                lore.add("§e● Already equipped in Move Slot #" + (equippedSlot + 1));
            } else {
                lore.add("§7Legal learnset move for " + state.ctx.working.species);
            }
            lore.add(" ");
            lore.add("§eClick to assign to Move Slot #" + (state.moveSlotIndex + 1));

            container.setItem(gridSlot, StudioUiHelper.socketItemButton(
                    theme,
                    isEquipped ? "minecraft:enchanted_book" : "minecraft:book",
                    (isEquipped ? "§a§l" : "§f") + move,
                    lore,
                    isEquipped
            ));
        }

        container.setItem(SLOT_BACK, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:arrow",
                "§e§lBack to Set Inspector",
                List.of("§7Return without changing Move Slot #" + (state.moveSlotIndex + 1) + "."),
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
                List.of("§7Showing §f" + Math.min(PAGE_SIZE, Math.max(0, moves.size() - startIdx)) + " §7of §f" + moves.size()),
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
            PickerState state,
            int slotId,
            int button
    ) {
        if (slotId == SLOT_BACK) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioSetInspectorMenu.reopen(player, state.ctx));
            return;
        }
        if (slotId == SLOT_CLOSE) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.closeMenu(player);
            return;
        }
        if (slotId == SLOT_CLEAR_MOVE) {
            state.ctx.setMoveSlot(state.moveSlotIndex, "");
            StudioUiHelper.playConfirm(player);
            StudioUiHelper.switchTo(player, () -> StudioSetInspectorMenu.reopen(player, state.ctx));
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
                        "Enter move search filter for " + state.ctx.working.species + ":",
                        query -> {
                            state.filter = query;
                            state.page = 0;
                            StudioUiHelper.switchTo(player, () -> reopen(player, state));
                        },
                        () -> StudioUiHelper.switchTo(player, () -> reopen(player, state))
                );
            }
            return;
        }
        if (slotId == SLOT_CUSTOM_MOVE) {
            StudioUiHelper.playClick(player);
            StudioChatInputManager.requestInput(
                    player,
                    "Type exact Pixelmon move name for Slot #" + (state.moveSlotIndex + 1) + ":",
                    input -> {
                        if (!PixelmonCompat.isValidMove(input)) {
                            StudioUiHelper.playError(player);
                            player.sendSystemMessage(Component.literal("§c[Draft Studio] Unknown Pixelmon move: \"" + input + "\"."));
                            StudioUiHelper.switchTo(player, () -> reopen(player, state));
                            return;
                        }
                        state.ctx.setMoveSlot(state.moveSlotIndex, input.trim());
                        StudioUiHelper.playSuccess(player);
                        StudioUiHelper.switchTo(player, () -> StudioSetInspectorMenu.reopen(player, state.ctx));
                    },
                    () -> StudioUiHelper.switchTo(player, () -> reopen(player, state))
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
            int totalPages = Math.max(1, (collectFilteredMoves(state).size() + PAGE_SIZE - 1) / PAGE_SIZE);
            if (state.page + 1 < totalPages) {
                state.page++;
                StudioUiHelper.playClick(player);
                render(container, state);
                SafeContainerMenu.refresh(player);
            }
            return;
        }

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

        List<String> moves = collectFilteredMoves(state);
        int idx = state.page * PAGE_SIZE + gridIdx;
        if (idx >= 0 && idx < moves.size()) {
            state.ctx.setMoveSlot(state.moveSlotIndex, moves.get(idx));
            StudioUiHelper.playConfirm(player);
            StudioUiHelper.switchTo(player, () -> StudioSetInspectorMenu.reopen(player, state.ctx));
        }
    }

    private static int findEquippedMoveSlot(StudioSetInspectorMenu.InspectorContext ctx, String move) {
        for (int i = 0; i < ctx.moveSlots.length; i++) {
            if (ctx.moveSlots[i] != null && ctx.moveSlots[i].equalsIgnoreCase(move)) {
                return i;
            }
        }
        return -1;
    }
}
