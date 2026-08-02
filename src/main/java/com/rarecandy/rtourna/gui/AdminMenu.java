package com.rarecandy.rtourna.gui;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

public class AdminMenu extends ChestMenu {
    public AdminMenu(int containerId, Inventory playerInventory, Container container) {
        super(MenuType.GENERIC_9x3, containerId, playerInventory, container, 3);
    }

    public static void open(ServerPlayer player) {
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

        player.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new AdminMenu(id, inv, container),
                Component.literal("Raffle Tournament - Admin Panel")
        ));
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId < 0 || slotId >= 27) return;

        if (player instanceof ServerPlayer serverPlayer && serverPlayer.hasPermissions(2)) {
            if (slotId == 10) {
                serverPlayer.closeContainer();
                TournamentManager.forceStartRaffle(serverPlayer, "low");
            } else if (slotId == 12) {
                serverPlayer.closeContainer();
                TournamentManager.forceStartRaffle(serverPlayer, "medium");
            } else if (slotId == 14) {
                serverPlayer.closeContainer();
                TournamentManager.forceStartRaffle(serverPlayer, "high");
            } else if (slotId == 16) {
                serverPlayer.closeContainer();
                TournamentManager.hardReset();
                serverPlayer.server.getPlayerList().broadcastSystemMessage(Component.literal("§c[Tournament] An admin has forcefully aborted and reset the tournament."), false);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}