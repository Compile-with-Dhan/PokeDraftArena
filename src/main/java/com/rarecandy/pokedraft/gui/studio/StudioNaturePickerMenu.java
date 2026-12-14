package com.rarecandy.pokedraft.gui.studio;

import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public final class StudioNaturePickerMenu {

    public record NatureSpec(String name, String boosted, String lowered, String colorCode, String iconItemId) {
        public boolean isNeutral() {
            return boosted.isEmpty() || lowered.isEmpty() || boosted.equals(lowered);
        }

        public String modifierSummary() {
            if (isNeutral()) {
                return "§7Neutral (No Stat Change)";
            }
            return "§a+10% " + boosted + " §8/ §c-10% " + lowered;
        }
    }

    private static final List<NatureSpec> ALL_NATURES = List.of(
            new NatureSpec("Lonely", "Atk", "Def", "§c", "minecraft:red_dye"),
            new NatureSpec("Brave", "Atk", "Spe", "§c", "minecraft:red_dye"),
            new NatureSpec("Adamant", "Atk", "SpA", "§c", "minecraft:red_dye"),
            new NatureSpec("Naughty", "Atk", "SpD", "§c", "minecraft:red_dye"),

            new NatureSpec("Bold", "Def", "Atk", "§6", "minecraft:orange_dye"),
            new NatureSpec("Relaxed", "Def", "Spe", "§6", "minecraft:orange_dye"),
            new NatureSpec("Impish", "Def", "SpA", "§6", "minecraft:orange_dye"),
            new NatureSpec("Lax", "Def", "SpD", "§6", "minecraft:orange_dye"),

            new NatureSpec("Modest", "SpA", "Atk", "§b", "minecraft:light_blue_dye"),
            new NatureSpec("Mild", "SpA", "Def", "§b", "minecraft:light_blue_dye"),
            new NatureSpec("Quiet", "SpA", "Spe", "§b", "minecraft:light_blue_dye"),
            new NatureSpec("Rash", "SpA", "SpD", "§b", "minecraft:light_blue_dye"),

            new NatureSpec("Calm", "SpD", "Atk", "§d", "minecraft:purple_dye"),
            new NatureSpec("Gentle", "SpD", "Def", "§d", "minecraft:purple_dye"),
            new NatureSpec("Sassy", "SpD", "Spe", "§d", "minecraft:purple_dye"),
            new NatureSpec("Careful", "SpD", "SpA", "§d", "minecraft:purple_dye"),

            new NatureSpec("Timid", "Spe", "Atk", "§a", "minecraft:lime_dye"),
            new NatureSpec("Hasty", "Spe", "Def", "§a", "minecraft:lime_dye"),
            new NatureSpec("Jolly", "Spe", "SpA", "§a", "minecraft:lime_dye"),
            new NatureSpec("Naive", "Spe", "SpD", "§a", "minecraft:lime_dye"),

            new NatureSpec("Hardy", "", "", "§7", "minecraft:light_gray_dye"),
            new NatureSpec("Docile", "", "", "§7", "minecraft:light_gray_dye"),
            new NatureSpec("Serious", "", "", "§7", "minecraft:light_gray_dye"),
            new NatureSpec("Bashful", "", "", "§7", "minecraft:light_gray_dye"),
            new NatureSpec("Quirky", "", "", "§7", "minecraft:light_gray_dye")
    );

    private static final int SLOT_INFO = 0;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_CLOSE = 53;

    private StudioNaturePickerMenu() {
    }

    public static String describeModifiers(String natureName) {
        if (natureName != null) {
            for (NatureSpec spec : ALL_NATURES) {
                if (spec.name().equalsIgnoreCase(natureName.trim())) {
                    return spec.modifierSummary();
                }
            }
        }
        return "§7Neutral (No Stat Change)";
    }

    public static void open(ServerPlayer player, StudioSetInspectorMenu.InspectorContext ctx) {
        if (player == null || ctx == null) {
            return;
        }
        SimpleContainer container = new SimpleContainer(54);
        render(container, ctx);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.studioBrowserTitle.resolve(theme.useResourcePack),
                (slotId, button, clickType) -> handleClick(player, ctx, slotId),
                null
        );
    }

    private static void render(SimpleContainer container, StudioSetInspectorMenu.InspectorContext ctx) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        StudioUiHelper.fillBackground(container, theme);

        String currentNature = ctx.working.nature.isEmpty() ? "Hardy" : ctx.working.nature;
        container.setItem(SLOT_INFO, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:compass",
                "§b§lNature Picker",
                List.of(
                        "§7Species: §f" + ctx.working.species,
                        "§7Current Nature: §e" + currentNature,
                        "§7Effect: " + describeModifiers(currentNature)
                ),
                false
        ));

        for (int i = 0; i < StudioUiHelper.ROSTER_GRID_SLOTS.length; i++) {
            int gridSlot = StudioUiHelper.ROSTER_GRID_SLOTS[i];
            if (i >= ALL_NATURES.size()) {
                container.setItem(gridSlot, ItemStack.EMPTY);
                continue;
            }
            NatureSpec spec = ALL_NATURES.get(i);
            boolean selected = spec.name().equalsIgnoreCase(currentNature);
            container.setItem(gridSlot, StudioUiHelper.socketItemButton(
                    theme,
                    spec.iconItemId(),
                    spec.colorCode() + "§l" + spec.name() + (selected ? " §e★" : ""),
                    List.of(
                            spec.modifierSummary(),
                            " ",
                            selected ? "§aCurrently selected." : "§eClick to apply " + spec.name()
                    ),
                    selected
            ));
        }

        container.setItem(SLOT_BACK, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:arrow",
                "§e§lBack to Set Inspector",
                List.of("§7Return without changing Nature."),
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

    private static void handleClick(ServerPlayer player, StudioSetInspectorMenu.InspectorContext ctx, int slotId) {
        if (slotId == SLOT_BACK) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioSetInspectorMenu.reopen(player, ctx));
            return;
        }
        if (slotId == SLOT_CLOSE) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.closeMenu(player);
            return;
        }

        for (int i = 0; i < StudioUiHelper.ROSTER_GRID_SLOTS.length && i < ALL_NATURES.size(); i++) {
            if (StudioUiHelper.ROSTER_GRID_SLOTS[i] == slotId) {
                ctx.working.nature = ALL_NATURES.get(i).name();
                StudioUiHelper.playConfirm(player);
                StudioUiHelper.switchTo(player, () -> StudioSetInspectorMenu.reopen(player, ctx));
                return;
            }
        }
    }
}
