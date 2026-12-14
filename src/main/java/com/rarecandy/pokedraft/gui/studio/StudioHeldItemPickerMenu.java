package com.rarecandy.pokedraft.gui.studio;

import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import com.rarecandy.pokedraft.gui.StudioChatInputManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class StudioHeldItemPickerMenu {

    private static final List<String> CURATED_ITEMS = List.of(
            "pixelmon:choice_scarf",
            "pixelmon:choice_band",
            "pixelmon:choice_specs",
            "pixelmon:leftovers",
            "pixelmon:life_orb",
            "pixelmon:focus_sash",
            "pixelmon:heavy_duty_boots",
            "pixelmon:assault_vest",
            "pixelmon:eviolite",
            "pixelmon:rocky_helmet",
            "pixelmon:expert_belt",
            "pixelmon:weakness_policy",
            "pixelmon:air_balloon",
            "pixelmon:loaded_dice",
            "pixelmon:clear_amulet",
            "pixelmon:covert_cloak",
            "pixelmon:black_sludge",
            "pixelmon:flame_orb",
            "pixelmon:toxic_orb",
            "pixelmon:light_clay",
            "pixelmon:mental_herb",
            "pixelmon:white_herb",
            "pixelmon:power_herb",
            "pixelmon:sitrus_berry",
            "pixelmon:lum_berry",
            "pixelmon:booster_energy",
            "pixelmon:muscle_band",
            "pixelmon:wise_glasses"
    );

    private static final int SLOT_INFO = 0;
    private static final int SLOT_SEARCH = 2;
    private static final int SLOT_HAND_ITEM = 6;
    private static final int SLOT_CUSTOM_ID = 8;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_CLOSE = 53;

    private static final class PickerState {
        final StudioSetInspectorMenu.InspectorContext ctx;
        String filter = "";

        PickerState(StudioSetInspectorMenu.InspectorContext ctx) {
            this.ctx = ctx;
        }
    }

    private StudioHeldItemPickerMenu() {
    }

    public static void open(ServerPlayer player, StudioSetInspectorMenu.InspectorContext ctx) {
        if (player == null || ctx == null) {
            return;
        }
        reopen(player, new PickerState(ctx));
    }

    private static void reopen(ServerPlayer player, PickerState state) {
        SimpleContainer container = new SimpleContainer(54);
        render(player, container, state);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.studioBrowserTitle.resolve(theme.useResourcePack),
                (slotId, button, clickType) -> handleClick(player, container, state, slotId, button),
                null
        );
    }

    private static List<String> collectFilteredItems(PickerState state) {
        String filterLower = state.filter != null ? state.filter.trim().toLowerCase(Locale.ROOT) : "";
        List<String> out = new ArrayList<>();
        for (String itemId : CURATED_ITEMS) {
            ItemStack resolved = PixelmonCompat.resolveHeldItemStack(itemId);
            if (resolved.isEmpty()) {
                continue;
            }
            if (filterLower.isEmpty()
                    || itemId.toLowerCase(Locale.ROOT).contains(filterLower)
                    || resolved.getHoverName().getString().toLowerCase(Locale.ROOT).contains(filterLower)) {
                out.add(itemId);
            }
        }
        return out;
    }

    private static void render(ServerPlayer player, SimpleContainer container, PickerState state) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        StudioUiHelper.fillBackground(container, theme);

        List<String> items = collectFilteredItems(state);
        String currentId = state.ctx.working.heldItem;
        String activeFilter = (state.filter == null || state.filter.isEmpty()) ? "None" : state.filter;

        container.setItem(SLOT_INFO, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:bundle",
                "§6§lHeld Item Picker",
                List.of(
                        "§7Species: §f" + state.ctx.working.species,
                        "§7Current Item: §e" + (currentId.isEmpty() ? "None" : currentId),
                        "§7Registered Tray Items: §b" + items.size()
                ),
                false
        ));

        container.setItem(SLOT_SEARCH, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:spyglass",
                "§b§lSearch Held Items",
                List.of(
                        "§7Current Filter: §e" + activeFilter,
                        " ",
                        "§eLeft-Click: §7Enter search filter",
                        "§cRight-Click: §7Clear filter"
                ),
                !activeFilter.equals("None")
        ));

        ItemStack mainHand = player.getMainHandItem();
        if (!mainHand.isEmpty()) {
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(mainHand.getItem());
            String handId = key != null ? key.toString() : "";
            container.setItem(SLOT_HAND_ITEM, StudioUiHelper.socketItemButton(
                    theme,
                    handId,
                    "§a§lUse Item In My Hand",
                    List.of(
                            "§7Held Item: §f" + mainHand.getHoverName().getString(),
                            "§7Registry ID: §e" + handId,
                            "§8Supports Mega Stones, Z-Crystals, Plates, etc.",
                            " ",
                            "§eClick to equip this item"
                    ),
                    true
            ));
        } else {
            container.setItem(SLOT_HAND_ITEM, StudioUiHelper.socketItemButton(
                    theme,
                    "minecraft:glass_bottle",
                    "§7Use Item In My Hand §8(Empty)",
                    List.of(
                            "§7Hold any Pixelmon held item in your",
                            "§7main hand and click here to apply it."
                    ),
                    false
            ));
        }

        container.setItem(SLOT_CUSTOM_ID, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:name_tag",
                "§d§lType Item ID / Clear",
                List.of(
                        "§eLeft-Click: §7Type exact item ID",
                        "§cRight-Click: §7Clear held item"
                ),
                false
        ));

        for (int i = 0; i < StudioUiHelper.ROSTER_GRID_SLOTS.length; i++) {
            int gridSlot = StudioUiHelper.ROSTER_GRID_SLOTS[i];
            if (i >= items.size()) {
                container.setItem(gridSlot, ItemStack.EMPTY);
                continue;
            }
            String itemId = items.get(i);
            ItemStack resolved = PixelmonCompat.resolveHeldItemStack(itemId);
            boolean selected = itemId.equalsIgnoreCase(currentId);
            container.setItem(gridSlot, theme.applyTooltip(
                    resolved,
                    Component.literal((selected ? "§a§l" : "§f") + resolved.getHoverName().getString() + (selected ? " §e★" : "")),
                    List.of(
                            Component.literal("§7ID: §e" + itemId),
                            Component.literal(" "),
                            Component.literal(selected ? "§aCurrently equipped." : "§eClick to equip")
                    ),
                    selected
            ));
        }

        container.setItem(SLOT_BACK, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:arrow",
                "§e§lBack to Set Inspector",
                List.of("§7Return without changing Held Item."),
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
        if (slotId == SLOT_SEARCH) {
            if (button == 1) {
                state.filter = "";
                StudioUiHelper.playClick(player);
                render(player, container, state);
                SafeContainerMenu.refresh(player);
            } else {
                StudioUiHelper.playClick(player);
                StudioChatInputManager.requestInput(
                        player,
                        "Enter held item name or ID filter:",
                        query -> {
                            state.filter = query;
                            StudioUiHelper.switchTo(player, () -> reopen(player, state));
                        },
                        () -> StudioUiHelper.switchTo(player, () -> reopen(player, state))
                );
            }
            return;
        }
        if (slotId == SLOT_HAND_ITEM) {
            ItemStack mainHand = player.getMainHandItem();
            if (mainHand.isEmpty()) {
                StudioUiHelper.playError(player);
                player.sendSystemMessage(Component.literal("§c[Draft Studio] Hold an item in your main hand first."));
                return;
            }
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(mainHand.getItem());
            if (key == null) {
                StudioUiHelper.playError(player);
                return;
            }
            state.ctx.working.heldItem = key.toString();
            StudioUiHelper.playSuccess(player);
            StudioUiHelper.switchTo(player, () -> StudioSetInspectorMenu.reopen(player, state.ctx));
            return;
        }
        if (slotId == SLOT_CUSTOM_ID) {
            if (button == 1) {
                state.ctx.working.heldItem = "";
                StudioUiHelper.playConfirm(player);
                StudioUiHelper.switchTo(player, () -> StudioSetInspectorMenu.reopen(player, state.ctx));
            } else {
                StudioUiHelper.playClick(player);
                StudioChatInputManager.requestInput(
                        player,
                        "Enter held item ID (e.g. pixelmon:choice_scarf):",
                        input -> {
                            String trimmed = input.trim();
                            ItemStack check = PixelmonCompat.resolveHeldItemStack(trimmed);
                            if (check.isEmpty()) {
                                StudioUiHelper.playError(player);
                                player.sendSystemMessage(Component.literal("§c[Draft Studio] Unknown item ID: \"" + trimmed + "\"."));
                                StudioUiHelper.switchTo(player, () -> reopen(player, state));
                                return;
                            }
                            state.ctx.working.heldItem = trimmed;
                            StudioUiHelper.playSuccess(player);
                            StudioUiHelper.switchTo(player, () -> StudioSetInspectorMenu.reopen(player, state.ctx));
                        },
                        () -> StudioUiHelper.switchTo(player, () -> reopen(player, state))
                );
            }
            return;
        }

        List<String> items = collectFilteredItems(state);
        for (int i = 0; i < StudioUiHelper.ROSTER_GRID_SLOTS.length && i < items.size(); i++) {
            if (StudioUiHelper.ROSTER_GRID_SLOTS[i] == slotId) {
                state.ctx.working.heldItem = items.get(i);
                StudioUiHelper.playConfirm(player);
                StudioUiHelper.switchTo(player, () -> StudioSetInspectorMenu.reopen(player, state.ctx));
                return;
            }
        }
    }
}
