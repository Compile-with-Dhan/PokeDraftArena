package com.rarecandy.pokedraft.gui;

import com.rarecandy.pokedraft.util.PermissionHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

public final class AdminMenu {

    private AdminMenu() {
    }

    public static void open(ServerPlayer player) {
        if (player == null) {
            return;
        }
        SimpleContainer container = new SimpleContainer(27);
        for (int i = 0; i < 27; i++) {
            container.setItem(i, new ItemStack(Items.GRAY_STAINED_GLASS_PANE));
        }

        ItemStack startLow = new ItemStack(Items.LIME_STAINED_GLASS_PANE);
        startLow.set(DataComponents.CUSTOM_NAME, Component.literal("§a§lStart Low Tier"));
        startLow.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("§7Force start queue for Low Tier"))));
        container.setItem(10, startLow);

        ItemStack startMedium = new ItemStack(Items.ORANGE_STAINED_GLASS_PANE);
        startMedium.set(DataComponents.CUSTOM_NAME, Component.literal("§6§lStart Medium Tier"));
        startMedium.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("§7Force start queue for Medium Tier"))));
        container.setItem(12, startMedium);

        ItemStack startHigh = new ItemStack(Items.RED_STAINED_GLASS_PANE);
        startHigh.set(DataComponents.CUSTOM_NAME, Component.literal("§c§lStart High Tier"));
        startHigh.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("§7Force start queue for High Tier"))));
        container.setItem(14, startHigh);

        ItemStack hardReset = new ItemStack(Items.BARRIER);
        hardReset.set(DataComponents.CUSTOM_NAME, Component.literal("§c§lHard Reset Tournament"));
        hardReset.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("§7Aborts current tournament & resets queues"))));
        container.setItem(16, hardReset);

        SafeContainerMenu.open(
                player,
                container,
                Component.literal("PokeDraft Arena - Admin Panel"),
                (slotId, button, clickType) -> handleClick(player, slotId),
                null
        );
    }

    private static void handleClick(ServerPlayer player, int slotId) {
        if (!PermissionHelper.hasAdminPermission(player)) {
            return;
        }
        if (slotId == 10) {
            runDeferredAction(player, () -> TournamentManager.forceStartTournament(player, "low"));
        } else if (slotId == 12) {
            runDeferredAction(player, () -> TournamentManager.forceStartTournament(player, "medium"));
        } else if (slotId == 14) {
            runDeferredAction(player, () -> TournamentManager.forceStartTournament(player, "high"));
        } else if (slotId == 16) {
            runDeferredAction(player, () -> {
                TournamentManager.hardReset();
                if (player.server != null) {
                    player.server.getPlayerList().broadcastSystemMessage(
                            Component.literal("§c[Tournament] An admin has forcefully aborted and reset the tournament."),
                            false
                    );
                }
            });
        }
    }

    private static void runDeferredAction(ServerPlayer player, Runnable action) {
        Runnable task = () -> {
            player.closeContainer();
            action.run();
        };
        if (player.server != null) {
            player.server.execute(task);
        } else {
            task.run();
        }
    }
}
