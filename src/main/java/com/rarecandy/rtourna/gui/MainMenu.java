package com.rarecandy.rtourna.gui;

import com.pixelmonmod.pixelmon.api.economy.BankAccountProxy;
import com.rarecandy.rtourna.config.ConfigManager;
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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class MainMenu extends ChestMenu {
    public MainMenu(int containerId, Inventory playerInventory, Container container) {
        super(MenuType.GENERIC_9x3, containerId, playerInventory, container, 3);
    }

    public static void open(ServerPlayer player) {
        SimpleContainer container = new SimpleContainer(27);
        for (int i = 0; i < 27; i++) {
            container.setItem(i, new ItemStack(Items.BLACK_STAINED_GLASS_PANE));
        }

        ItemStack low = new ItemStack(Items.LIME_WOOL);
        low.set(DataComponents.CUSTOM_NAME, Component.literal("§a§lLow Tier Entry"));
        low.set(DataComponents.LORE, new ItemLore(formatLore(ConfigManager.lowTierLore, ConfigManager.lowBet)));
        container.setItem(11, low);

        ItemStack medium = new ItemStack(Items.ORANGE_WOOL);
        medium.set(DataComponents.CUSTOM_NAME, Component.literal("§6§lMedium Tier Entry"));
        medium.set(DataComponents.LORE, new ItemLore(formatLore(ConfigManager.mediumTierLore, ConfigManager.mediumBet)));
        container.setItem(13, medium);

        ItemStack high = new ItemStack(Items.RED_WOOL);
        high.set(DataComponents.CUSTOM_NAME, Component.literal("§c§lHigh Tier Entry"));
        high.set(DataComponents.LORE, new ItemLore(formatLore(ConfigManager.highTierLore, ConfigManager.highBet)));
        container.setItem(15, high);

        ItemStack status = new ItemStack(Items.CLOCK);
        status.set(DataComponents.CUSTOM_NAME, Component.literal("§b§lTournament Queue Status"));
        List<Component> statusLore = new ArrayList<>();
        statusLore.add(Component.literal("§7Low Tier Queue: §b" + TournamentManager.getQueueSize("low") + " / " + ConfigManager.lowPlayersRequired));
        statusLore.add(Component.literal("§7Medium Tier Queue: §b" + TournamentManager.getQueueSize("medium") + " / " + ConfigManager.mediumPlayersRequired));
        statusLore.add(Component.literal("§7High Tier Queue: §b" + TournamentManager.getQueueSize("high") + " / " + ConfigManager.highPlayersRequired));
        statusLore.add(Component.literal("§7Active Tournament: " + (TournamentManager.activeTier != null ? "§c" + TournamentManager.activeTier.toUpperCase() : "§aNone")));
        status.set(DataComponents.LORE, new ItemLore(statusLore));
        container.setItem(22, status);

        if (player.hasPermissions(2)) {
            ItemStack admin = new ItemStack(Items.COMMAND_BLOCK);
            admin.set(DataComponents.CUSTOM_NAME, Component.literal("§4§lAdmin Panel"));
            admin.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("§7Click to manage the tournament."))));
            container.setItem(26, admin);
        }

        player.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new MainMenu(id, inv, container),
                Component.literal("Raffle Tournament - Main Menu")
        ));
    }

    private static List<Component> formatLore(List<String> rawLore, int betAmount) {
        List<Component> formatted = new ArrayList<>();
        for (String line : rawLore) {
            formatted.add(Component.literal(line.replace("%amount%", String.valueOf(betAmount))));
        }
        return formatted;
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId < 0 || slotId >= 27) return;

        if (player instanceof ServerPlayer serverPlayer) {
            if (slotId == 11) processBet(serverPlayer, "low", ConfigManager.lowBet);
            else if (slotId == 13) processBet(serverPlayer, "medium", ConfigManager.mediumBet);
            else if (slotId == 15) processBet(serverPlayer, "high", ConfigManager.highBet);
            else if (slotId == 26 && serverPlayer.hasPermissions(2)) {
                AdminMenu.open(serverPlayer);
            }
        }
    }

    private static void processBet(ServerPlayer player, String tier, int requiredAmount) {
        player.closeContainer();
        BankAccountProxy.getBankAccount(player).thenAccept(account -> {
            player.server.execute(() -> {
                if (account != null) {
                    BigDecimal cost = BigDecimal.valueOf(requiredAmount);
                    if (account.getBalance().compareTo(cost) >= 0) {
                        account.take(cost);
                        TournamentManager.join(player, tier);
                    } else {
                        player.sendSystemMessage(Component.literal("§cInsufficient funds. You need $" + requiredAmount));
                    }
                } else {
                    player.sendSystemMessage(Component.literal("§cCould not locate bank account."));
                }
            });
        });
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}