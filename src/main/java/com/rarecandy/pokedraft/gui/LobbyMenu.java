package com.rarecandy.pokedraft.gui;

import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.compat.EconomyBridge;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.match.BracketManager;
import com.rarecandy.pokedraft.util.PermissionHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class LobbyMenu {

    private static final Set<Integer> BRONZE_SLOTS = Set.of(0, 1, 2, 9, 10, 11, 18, 19, 20, 27, 28, 29);
    private static final Set<Integer> SILVER_SLOTS = Set.of(3, 4, 5, 12, 13, 14, 21, 22, 23, 30, 31, 32);
    private static final Set<Integer> MASTERS_SLOTS = Set.of(6, 7, 8, 15, 16, 17, 24, 25, 26, 33, 34, 35);
    private static final Set<Integer> RULES_SLOTS = Set.of(36, 37, 45, 46);
    private static final Set<Integer> LEAVE_SLOTS = Set.of(43, 44, 52, 53);

    private static final Map<UUID, SimpleContainer> OPEN_LOBBIES = new ConcurrentHashMap<>();

    private LobbyMenu() {
    }

    public static void open(ServerPlayer player) {
        SimpleContainer container = new SimpleContainer(54);
        UUID uuid = player.getUUID();
        OPEN_LOBBIES.put(uuid, container);
        render(player, container);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.lobby.resolve(theme.useResourcePack),
                (slotId, clickType) -> handleClick(player, slotId),
                manual -> OPEN_LOBBIES.remove(uuid)
        );
    }

    public static void refreshAllOpen() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        for (Map.Entry<UUID, SimpleContainer> entry : OPEN_LOBBIES.entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null) {
                render(player, entry.getValue());
                SafeContainerMenu.refresh(player);
            } else {
                OPEN_LOBBIES.remove(entry.getKey());
            }
        }
    }

    private static void render(ServerPlayer player, SimpleContainer container) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        ItemStack bg = theme.buildFiller();
        for (int i = 0; i < 54; i++) {
            container.setItem(i, bg.copy());
        }

        renderCupCard(
                player, container, theme, BRONZE_SLOTS, 10,
                theme.bronzeCup, "minecraft:lime_stained_glass_pane",
                "§a§lBronze Cup", "low", ConfigManager.lowBet, ConfigManager.lowPlayersRequired
        );
        renderCupCard(
                player, container, theme, SILVER_SLOTS, 13,
                theme.silverCup, "minecraft:orange_stained_glass_pane",
                "§6§lSilver Cup", "medium", ConfigManager.mediumBet, ConfigManager.mediumPlayersRequired
        );
        renderCupCard(
                player, container, theme, MASTERS_SLOTS, 16,
                theme.grandMasters, "minecraft:red_stained_glass_pane",
                "§c§lGrand Masters", "high", ConfigManager.highBet, ConfigManager.highPlayersRequired
        );

        List<Component> rulesLore = List.of(
                Component.literal("§7Draft a 6-Pokemon squad:"),
                Component.literal("§e- §fSlot 1: §6Captain Pack §7(high BST pool)"),
                Component.literal("§e- §fSlots 2-6: §bStandard Packs"),
                Component.literal("§e- §fChemistry: §3Shared Types & Gen boost tiers!"),
                Component.literal("§e- §fTiers: §7Iron §8-> §aEmerald §8-> §bSapphire §8-> §dAmethyst §8-> §6Apex")
        );
        for (int slot : RULES_SLOTS) {
            if (theme.useResourcePack || slot == 45) {
                container.setItem(slot, theme.buildIcon(theme.rulesBook, Component.literal("§e§lPokeDraft Rules"), rulesLore, false, true));
            } else {
                container.setItem(slot, theme.buildVanillaPane("minecraft:yellow_stained_glass_pane", Component.literal("§e§lPokeDraft Rules"), rulesLore));
            }
        }

        List<Component> statusLore = new ArrayList<>();
        if (TournamentManager.isLobbyCountdownActive()) {
            int remSec = TournamentManager.getLobbyCountdownSecondsRemaining();
            String cup = TournamentManager.getCupDisplayName(TournamentManager.getLobbyCountdownTier());
            statusLore.add(Component.literal("§eCountdown Active: §f" + TournamentManager.formatTimer(remSec)));
            statusLore.add(Component.literal("§7Cup: §6" + cup));
            statusLore.add(Component.literal("§7Pot: §a" + ConfigManager.formatCurrency(TournamentManager.getLobbyPotPreview())));
        } else {
            statusLore.add(Component.literal("§7Bronze Cup: §b" + TournamentManager.getQueueSize("low") + " / " + ConfigManager.lowPlayersRequired));
            statusLore.add(Component.literal("§7Silver Cup: §b" + TournamentManager.getQueueSize("medium") + " / " + ConfigManager.mediumPlayersRequired));
            statusLore.add(Component.literal("§7Grand Masters: §b" + TournamentManager.getQueueSize("high") + " / " + ConfigManager.highPlayersRequired));
        }
        statusLore.add(Component.literal(" "));
        statusLore.add(Component.literal("§7Active Event: " + (TournamentManager.activeTier != null ? "§c" + TournamentManager.activeTier.toUpperCase() : "§aOpen")));
        if (TournamentManager.currentPot > 0) {
            statusLore.add(Component.literal("§7Current Pot: §e" + ConfigManager.formatCurrency(TournamentManager.currentPot)));
        }
        container.setItem(40, theme.buildIcon(
                theme.statusClock,
                Component.literal("§b§lLive Status & Pot"),
                statusLore,
                TournamentManager.isLobbyCountdownActive(),
                true
        ));

        if (TournamentManager.isQueued(player.getUUID())) {
            List<Component> leaveLore = List.of(
                    Component.literal("§7Click to leave your current queue"),
                    Component.literal("§7and receive a full entry fee refund.")
            );
            for (int slot : LEAVE_SLOTS) {
                if (theme.useResourcePack || slot == 52) {
                    container.setItem(slot, theme.buildIcon(theme.leaveQueue, Component.literal("§c§lLeave Queue"), leaveLore, false, true));
                } else {
                    container.setItem(slot, theme.buildVanillaPane("minecraft:red_stained_glass_pane", Component.literal("§c§lLeave Queue"), leaveLore));
                }
            }
        }

        if (PermissionHelper.hasAdminPermission(player)) {
            container.setItem(49, theme.buildIcon(
                    theme.adminPanel,
                    Component.literal("§4§lAdmin Panel"),
                    List.of(Component.literal("§7Click to manage the tournament.")),
                    false,
                    false
            ));
        }
    }

    private static void renderCupCard(
            ServerPlayer player,
            SimpleContainer container,
            GuiThemeConfig theme,
            Set<Integer> slots,
            int centerSlot,
            GuiThemeConfig.IconSpec cupSpec,
            String borderPaneId,
            String title,
            String tierKey,
            int entryFee,
            int requiredPlayers
    ) {
        int joined = TournamentManager.getQueueSize(tierKey);
        int expectedPlayers = Math.max(joined, requiredPlayers);
        int grossPot = expectedPlayers * entryFee;
        int estimatedPot = BracketManager.getDistributablePot(grossPot, expectedPlayers);
        double[] splits = BracketManager.getNormalizedPodiumPercentages(expectedPlayers);
        String splitText;
        if (expectedPlayers <= 1) {
            splitText = "§7Splits: §61st 100%";
        } else if (expectedPlayers == 2) {
            splitText = "§7Splits: §61st " + Math.round(splits[0]) + "% §7| §f2nd " + Math.round(splits[1]) + "%";
        } else {
            splitText = "§7Splits: §61st " + Math.round(splits[0]) + "% §7| §f2nd " + Math.round(splits[1]) + "% §7| §c3rd " + Math.round(splits[2]) + "%";
        }
        String potLine = "§7Prize Pool: §a" + ConfigManager.formatCurrency(estimatedPot);
        if (expectedPlayers >= 2 && ConfigManager.houseCutPercent > 0.0) {
            double clampedFee = Math.max(0.0, Math.min(50.0, ConfigManager.houseCutPercent));
            String feeLabel = clampedFee == Math.rint(clampedFee)
                    ? String.valueOf((int) clampedFee)
                    : String.format(java.util.Locale.ROOT, "%.1f", clampedFee);
            potLine += " §8(-" + feeLabel + "% fee)";
        }

        List<Component> lore = new ArrayList<>();
        lore.add(Component.literal("§7Joined: §b" + joined + " / " + requiredPlayers));
        lore.add(Component.literal("§7Entry Fee: §e" + ConfigManager.formatCurrency(entryFee)));
        lore.add(Component.literal(potLine));
        lore.add(Component.literal(splitText));
        List<String> customLore = ConfigManager.getTierLore(tierKey);
        if (customLore != null && !customLore.isEmpty()) {
            for (String rawLine : customLore) {
                if (rawLine == null) {
                    continue;
                }
                String formattedLine = formatTierLoreLine(rawLine, entryFee);
                if (formattedLine.isBlank() || formattedLine.contains("Entry Fee:") || formattedLine.contains("Click to pay")) {
                    continue;
                }
                lore.add(Component.literal(formattedLine));
            }
        }
        lore.add(Component.literal(" "));
        if (PermissionHelper.canJoinTier(player, tierKey)) {
            lore.add(Component.literal("§eClick to join queue!"));
        } else {
            String missingNode = PermissionHelper.hasPermission(player, PermissionHelper.PLAY)
                    ? PermissionHelper.getTierPermissionNode(tierKey)
                    : PermissionHelper.PLAY;
            lore.add(Component.literal("§cLocked §7(Missing permission: §c" + missingNode + "§7)"));
        }

        for (int slot : slots) {
            if (theme.useResourcePack) {
                container.setItem(slot, theme.buildIcon(cupSpec, Component.literal(title), lore, false, true));
            } else if (slot == centerSlot) {
                container.setItem(slot, theme.buildIcon(cupSpec, Component.literal(title), lore, false, false));
            } else {
                container.setItem(slot, theme.buildVanillaPane(borderPaneId, Component.literal(title), lore));
            }
        }
    }

    public static String formatTierLoreLine(String rawLine, int entryFee) {
        if (rawLine == null) {
            return "";
        }
        String formattedAmount = ConfigManager.formatCurrency(entryFee);
        return rawLine.replace("$%amount%", formattedAmount).replace("%amount%", formattedAmount);
    }

    private static void handleClick(ServerPlayer player, int slotId) {
        if (BRONZE_SLOTS.contains(slotId)) {
            player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.MASTER, 0.7F, 1.0F);
            processBet(player, "low", ConfigManager.lowBet);
        } else if (SILVER_SLOTS.contains(slotId)) {
            player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.MASTER, 0.7F, 1.0F);
            processBet(player, "medium", ConfigManager.mediumBet);
        } else if (MASTERS_SLOTS.contains(slotId)) {
            player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.MASTER, 0.7F, 1.0F);
            processBet(player, "high", ConfigManager.highBet);
        } else if (LEAVE_SLOTS.contains(slotId) && TournamentManager.isQueued(player.getUUID())) {
            player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.MASTER, 0.7F, 0.9F);
            TournamentManager.leave(player);
            refreshAllOpen();
        } else if (slotId == 49 && PermissionHelper.hasAdminPermission(player)) {
            player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.MASTER, 0.7F, 1.0F);
            SafeContainerMenu.markInternalTransition(player.getUUID());
            AdminMenu.open(player);
        }
    }

    private static void processBet(ServerPlayer player, String tier, int requiredAmount) {
        SafeContainerMenu.closeSafely(player);
        if (!TournamentManager.canJoin(player, tier)) {
            return;
        }
        UUID uuid = player.getUUID();
        if (!TournamentManager.markPaymentPending(uuid)) {
            player.sendSystemMessage(Component.literal("§cYour entry payment is already being processed."));
            return;
        }

        BigDecimal cost = BigDecimal.valueOf(requiredAmount);
        EconomyBridge.getBalance(player).whenComplete((balance, error) -> {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server == null) {
                TournamentManager.clearPaymentPending(uuid);
                return;
            }
            server.execute(() -> {
                ServerPlayer currentPlayer = server.getPlayerList().getPlayer(uuid);
                if (currentPlayer == null) {
                    TournamentManager.clearPaymentPending(uuid);
                    return;
                }
                if (error != null || balance == null) {
                    TournamentManager.clearPaymentPending(uuid);
                    currentPlayer.sendSystemMessage(Component.literal("§cCould not locate bank account."));
                    return;
                }
                if (balance.compareTo(cost) < 0) {
                    TournamentManager.clearPaymentPending(uuid);
                    currentPlayer.sendSystemMessage(Component.literal("§cInsufficient funds. You need " + ConfigManager.formatCurrency(requiredAmount)));
                    return;
                }
                if (!TournamentManager.canJoin(currentPlayer, tier)) {
                    TournamentManager.clearPaymentPending(uuid);
                    return;
                }
                EconomyBridge.withdraw(currentPlayer, cost).whenComplete((success, withdrawError) -> {
                    server.execute(() -> {
                        TournamentManager.clearPaymentPending(uuid);
                        ServerPlayer onlinePlayer = server.getPlayerList().getPlayer(uuid);
                        if (withdrawError != null || !Boolean.TRUE.equals(success)) {
                            if (onlinePlayer != null) {
                                onlinePlayer.sendSystemMessage(Component.literal("§cInsufficient funds. You need " + ConfigManager.formatCurrency(requiredAmount)));
                            }
                            return;
                        }
                        if (onlinePlayer == null || !TournamentManager.join(onlinePlayer, tier)) {
                            TournamentManager.refundPlayer(uuid, requiredAmount);
                        } else {
                            refreshAllOpen();
                        }
                    });
                });
            });
        });
    }
}
