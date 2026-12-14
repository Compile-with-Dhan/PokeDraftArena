package com.rarecandy.pokedraft.gui.studio;

import com.mojang.logging.LogUtils;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.LoadoutRepository;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class StudioUiHelper {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final int[] ROSTER_GRID_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private StudioUiHelper() {
    }

    public static void fillBackground(SimpleContainer container, GuiThemeConfig theme) {
        ItemStack bg = theme.buildFiller();
        for (int i = 0; i < container.getContainerSize(); i++) {
            container.setItem(i, bg.copy());
        }
    }

    public static ItemStack cabinetBevelButton(
            GuiThemeConfig theme,
            String vanillaItemId,
            String title,
            List<String> loreLines,
            boolean glint
    ) {
        List<Component> lore = toComponents(loreLines);
        return theme.buildIcon(
                new GuiThemeConfig.IconSpec(vanillaItemId, 9000, false),
                Component.literal(title),
                lore,
                glint,
                true
        );
    }

    public static ItemStack socketItemButton(
            GuiThemeConfig theme,
            String vanillaItemId,
            String title,
            List<String> loreLines,
            boolean glint
    ) {
        List<Component> lore = toComponents(loreLines);
        return theme.buildIcon(
                new GuiThemeConfig.IconSpec(vanillaItemId, 0, false),
                Component.literal(title),
                lore,
                glint,
                false
        );
    }

    public static List<Component> toComponents(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        List<Component> out = new ArrayList<>(lines.size());
        for (String line : lines) {
            out.add(Component.literal(line));
        }
        return out;
    }

    public static void switchTo(ServerPlayer player, Runnable opener) {
        if (player == null || opener == null) {
            return;
        }
        Runnable deferred = () -> {
            try {
                SafeContainerMenu.markInternalTransition(player.getUUID());
                opener.run();
            } catch (Throwable t) {
                LOGGER.error("[PokeDraft] Studio menu transition failed for {}", player.getScoreboardName(), t);
                player.sendSystemMessage(Component.literal("§c[PokeDraft] Failed to open Studio panel: "
                        + SafeContainerMenu.describeError(t)));
            }
        };
        if (player.server != null) {
            player.server.execute(deferred);
        } else {
            deferred.run();
        }
    }

    public static void closeMenu(ServerPlayer player) {
        SafeContainerMenu.closeSafely(player);
    }

    public static void playClick(ServerPlayer player) {
        if (player != null) {
            player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.MASTER, 0.7F, 1.1F);
        }
    }

    public static void playConfirm(ServerPlayer player) {
        if (player != null) {
            player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.MASTER, 0.85F, 1.2F);
        }
    }

    public static void playSuccess(ServerPlayer player) {
        if (player != null) {
            player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.MASTER, 0.9F, 1.25F);
        }
    }

    public static void playError(ServerPlayer player) {
        if (player != null) {
            player.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.MASTER, 0.8F, 1.0F);
        }
    }

    public static List<Component> buildLoadoutLore(LoadoutRepository.LoadoutEntry entry, List<String> footerLines) {
        return buildLoadoutLore(entry, null, footerLines);
    }

    public static List<Component> buildLoadoutLore(
            LoadoutRepository.LoadoutEntry entry,
            DraftTier tierContext,
            List<String> footerLines
    ) {
        List<Component> lore = new ArrayList<>();
        String formLabel = (entry.form != null && !entry.form.isEmpty()) ? entry.form : "Default";
        int bst = PixelmonCompat.getSpeciesBaseStatTotal(entry.species, entry.form);
        lore.add(Component.literal("§7Species: §f" + entry.species + " §8(Form: " + formLabel + ")"));
        lore.add(Component.literal("§7BST: " + (bst > 0 ? "§e" + bst : "§8Unknown")));
        if (tierContext != null && bst > 0 && !ConfigManager.isWithinTierBstRange(tierContext, bst)) {
            lore.add(Component.literal("§e⚠ Outside " + GuiThemeConfig.tierDisplayName(tierContext)
                    + " BST range (" + ConfigManager.formatTierBstRange(tierContext) + ")"));
        }
        lore.add(Component.literal("§7Ability: §b" + valueOrNone(entry.ability)));
        lore.add(Component.literal("§7Nature: §b" + valueOrNone(entry.nature)));
        lore.add(Component.literal("§7Held Item: §b" + valueOrNone(entry.heldItem)));
        lore.add(Component.literal("§7IVs: §f" + formatStatMap(entry.ivs, 31)));
        lore.add(Component.literal("§7EVs: §f" + formatStatMap(entry.evs, 0)));
        lore.add(Component.literal("§eMoves:"));
        if (entry.moves == null || entry.moves.isEmpty()) {
            lore.add(Component.literal("§8- None"));
        } else {
            for (int i = 0; i < Math.min(4, entry.moves.size()); i++) {
                lore.add(Component.literal("§7- §a" + entry.moves.get(i)));
            }
        }
        lore.add(Component.literal("§7Weight: §e" + String.format(Locale.ROOT, "%.2f", entry.weight)
                + " §8| §7Captain-Only: " + (entry.captainOnly ? "§6Yes" : "§aNo")
                + (entry.shiny ? " §8| §b★ Shiny" : "")));
        if (footerLines != null && !footerLines.isEmpty()) {
            lore.add(Component.literal(" "));
            for (String line : footerLines) {
                lore.add(Component.literal(line));
            }
        }
        return lore;
    }

    public static String formatStatMap(Map<String, Integer> map, int defaultVal) {
        String[] keys = {"hp", "attack", "defense", "spatk", "spdef", "speed"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < keys.length; i++) {
            if (i > 0) {
                sb.append('/');
            }
            int v = defaultVal;
            if (map != null && map.containsKey(keys[i]) && map.get(keys[i]) != null) {
                v = map.get(keys[i]);
            }
            sb.append(v);
        }
        return sb.toString();
    }

    private static String valueOrNone(String value) {
        return (value == null || value.trim().isEmpty()) ? "None" : value.trim();
    }
}
