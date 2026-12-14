package com.rarecandy.pokedraft.gui;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.rarecandy.pokedraft.compat.EconomyBridge;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.db.DatabaseManager;
import com.rarecandy.pokedraft.draft.DraftEngine;
import com.rarecandy.pokedraft.draft.DraftSession;
import com.rarecandy.pokedraft.draft.DraftedSlot;
import com.rarecandy.pokedraft.integration.DiscordWebhookService;
import com.rarecandy.pokedraft.match.BracketManager;
import com.rarecandy.pokedraft.match.TournamentScheduler;
import com.rarecandy.pokedraft.model.PlayerData;
import com.rarecandy.pokedraft.util.BackupManager;
import com.rarecandy.pokedraft.util.PermissionHelper;
import com.rarecandy.pokedraft.util.ServerTaskScheduler;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class TournamentManager {
    public static final String DRAFT_OPENER_TAG = "pokedraft_draft_opener";
    private static final Map<UUID, Integer> draftConsoleSlots = new ConcurrentHashMap<>();

    public static final Map<String, Map<UUID, PlayerData>> tierQueues = Map.of(
            "low", new HashMap<>(),
            "medium", new HashMap<>(),
            "high", new HashMap<>()
    );

    public static final Map<UUID, PlayerData> activeTournamentPlayers = new HashMap<>();
    private static final Set<UUID> pendingPayments = new HashSet<>();

    public static String activeTier = null;
    public static boolean tournamentLocked = false;
    public static boolean countdownActive = false;
    public static int currentPot = 0;

    private static ServerTaskScheduler.ScheduledTask lobbyCountdownTask = null;
    private static String lobbyCountdownTier = null;
    private static int lobbyCountdownSecondsRemaining = 0;
    private static int lobbyCountdownTotalSeconds = 0;
    private static boolean scheduledCountdownActive = false;
    private static final Set<Integer> announcedMilestones = new HashSet<>();

    private static ServerTaskScheduler.ScheduledTask draftUiRefreshTask = null;

    public static int getQueueSize(String tier) {
        Map<UUID, PlayerData> q = tierQueues.get(tier.toLowerCase());
        return q != null ? q.size() : 0;
    }

    public static int getBetAmount(String tier) {
        if ("medium".equalsIgnoreCase(tier)) return ConfigManager.mediumBet;
        if ("high".equalsIgnoreCase(tier)) return ConfigManager.highBet;
        return ConfigManager.lowBet;
    }

    public static String getCupDisplayName(String tier) {
        if ("medium".equalsIgnoreCase(tier)) return "Silver Cup";
        if ("high".equalsIgnoreCase(tier)) return "Grand Masters";
        return "Bronze Cup";
    }

    public static String formatTimer(int totalSeconds) {
        int safe = Math.max(0, totalSeconds);
        int mins = safe / 60;
        int secs = safe % 60;
        return String.format("%02d:%02d", mins, secs);
    }

    public static boolean isLobbyCountdownActive() {
        return lobbyCountdownTask != null && lobbyCountdownTier != null;
    }

    public static String getLobbyCountdownTier() {
        return lobbyCountdownTier;
    }

    public static int getLobbyCountdownSecondsRemaining() {
        return lobbyCountdownSecondsRemaining;
    }

    public static int getLobbyPotPreview() {
        if (lobbyCountdownTier == null) {
            return 0;
        }
        return getQueueSize(lobbyCountdownTier) * getBetAmount(lobbyCountdownTier);
    }

    public static boolean isQueued(UUID uuid) {
        for (Map<UUID, PlayerData> queue : tierQueues.values()) {
            if (queue.containsKey(uuid)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isPlayerInActiveTournament(UUID uuid) {
        return tournamentLocked && activeTournamentPlayers.containsKey(uuid);
    }

    public static boolean isDraftOpenerItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData != null && customData.copyTag().getBoolean(DRAFT_OPENER_TAG);
    }

    public static ItemStack createDraftConsoleItem() {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        int modelData = theme.captainCapsule != null ? theme.captainCapsule.packModelData : 9008;
        ItemStack stack = PixelmonCompat.createDraftConsoleIcon(theme.useResourcePack, modelData);
        if (theme.useResourcePack && modelData > 0) {
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(modelData));
        }
        stack.set(DataComponents.CUSTOM_NAME, GuiThemeConfig.nonItalic("§6§lDraft Console §7(Right-Click)"));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                GuiThemeConfig.nonItalic("§7Right-click to open your PokeDraft screen."),
                GuiThemeConfig.nonItalic("§eLocked during active drafting.")
        )));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        stack.set(DataComponents.HIDE_ADDITIONAL_TOOLTIP, Unit.INSTANCE);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(DRAFT_OPENER_TAG, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static boolean hasDraftOpenerItem(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isDraftOpenerItem(player.getInventory().getItem(i))) {
                return true;
            }
        }
        return false;
    }

    public static void giveDraftConsoleItem(ServerPlayer player) {
        if (player == null) {
            return;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isDraftOpenerItem(player.getInventory().getItem(i))) {
                draftConsoleSlots.put(player.getUUID(), i);
                return;
            }
        }
        int targetSlot = player.getInventory().getItem(4).isEmpty() ? 4 : player.getInventory().getFreeSlot();
        if (targetSlot < 0 || targetSlot >= player.getInventory().getContainerSize()) {
            return;
        }
        player.getInventory().setItem(targetSlot, createDraftConsoleItem());
        if (targetSlot < 9) {
            player.getInventory().selected = targetSlot;
        }
        draftConsoleSlots.put(player.getUUID(), targetSlot);
        player.inventoryMenu.broadcastChanges();
    }

    public static void removeDraftConsoleItem(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Integer tracked = draftConsoleSlots.remove(player.getUUID());
        if (tracked != null && tracked >= 0 && tracked < player.getInventory().getContainerSize()) {
            if (isDraftOpenerItem(player.getInventory().getItem(tracked))) {
                player.getInventory().setItem(tracked, ItemStack.EMPTY);
            }
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isDraftOpenerItem(player.getInventory().getItem(i))) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
        player.inventoryMenu.broadcastChanges();
    }

    public static Collection<ServerPlayer> getOnlineActivePlayers() {
        List<ServerPlayer> online = new ArrayList<>();
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return online;
        }
        for (UUID uuid : activeTournamentPlayers.keySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null && !player.hasDisconnected()) {
                online.add(player);
            }
        }
        return online;
    }

    public static boolean markPaymentPending(UUID uuid) {
        return pendingPayments.add(uuid);
    }

    public static void clearPaymentPending(UUID uuid) {
        pendingPayments.remove(uuid);
    }

    public static boolean canJoin(ServerPlayer player, String betTier) {
        if (player == null || betTier == null) {
            return false;
        }
        String tier = betTier.toLowerCase();
        if (!PermissionHelper.hasPermission(player, PermissionHelper.PLAY)) {
            player.sendSystemMessage(Component.literal("§cYou do not have permission (" + PermissionHelper.PLAY + ") to play PokeDraft Arena."));
            return false;
        }
        String tierNode = PermissionHelper.getTierPermissionNode(tier);
        if (!PermissionHelper.hasPermission(player, tierNode)) {
            player.sendSystemMessage(Component.literal("§cYou do not have permission (" + tierNode + ") to enter " + getCupDisplayName(tier) + "."));
            return false;
        }
        if (tournamentLocked && activeTier != null) {
            player.sendSystemMessage(Component.literal("§cA tournament (" + activeTier.toUpperCase() + ") is currently running. Please wait."));
            return false;
        }

        if (isLobbyCountdownActive() && !tier.equals(lobbyCountdownTier)) {
            player.sendSystemMessage(Component.literal("§cThe " + getCupDisplayName(lobbyCountdownTier) + " countdown is already running!"));
            return false;
        }

        Map<UUID, PlayerData> queue = tierQueues.get(tier);
        if (queue == null) {
            player.sendSystemMessage(Component.literal("§cInvalid tournament tier."));
            return false;
        }

        UUID uuid = player.getUUID();
        if (activeTournamentPlayers.containsKey(uuid)) {
            player.sendSystemMessage(Component.literal("§cYou are already in an active tournament!"));
            return false;
        }

        for (Map.Entry<String, Map<UUID, PlayerData>> entry : tierQueues.entrySet()) {
            if (entry.getValue().containsKey(uuid)) {
                player.sendSystemMessage(Component.literal("§cAlready in the " + entry.getKey().toUpperCase() + " queue!"));
                return false;
            }
        }

        if (!ConfigManager.allowSameIpJoin && !PermissionHelper.hasAdminPermission(player)) {
            String ip = normalizeIp(player.getIpAddress());
            if (!ip.isEmpty()) {
                if (hasMatchingIp(activeTournamentPlayers.values(), uuid, ip, player.server)) {
                    player.sendSystemMessage(Component.literal("§cAnother account from your IP address is already participating in this tournament."));
                    return false;
                }
                for (Map<UUID, PlayerData> queued : tierQueues.values()) {
                    if (hasMatchingIp(queued.values(), uuid, ip, player.server)) {
                        player.sendSystemMessage(Component.literal("§cAnother account from your IP address is already queued for a tournament."));
                        return false;
                    }
                }
            }
        }

        return true;
    }

    private static String normalizeIp(String rawIp) {
        if (rawIp == null) {
            return "";
        }
        String clean = rawIp.trim().toLowerCase(java.util.Locale.ROOT);
        if (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        return clean;
    }

    private static boolean hasMatchingIp(Collection<PlayerData> players, UUID joiningUuid, String joiningIp, MinecraftServer server) {
        for (PlayerData existing : players) {
            if (existing == null || existing.getPlayerUUID().equals(joiningUuid)) {
                continue;
            }
            String existingIp = normalizeIp(existing.getIpAddress());
            if (existingIp.isEmpty() && server != null) {
                ServerPlayer online = server.getPlayerList().getPlayer(existing.getPlayerUUID());
                if (online != null) {
                    existingIp = normalizeIp(online.getIpAddress());
                }
            }
            if (!existingIp.isEmpty() && existingIp.equals(joiningIp)) {
                return true;
            }
        }
        return false;
    }

    public static boolean join(ServerPlayer player, String betTier) {
        if (!canJoin(player, betTier)) {
            return false;
        }

        String tier = betTier.toLowerCase();
        Map<UUID, PlayerData> queue = tierQueues.get(tier);

        PlayerData data = new PlayerData(player.getUUID(), player.getName().getString(), tier);
        data.setOriginalPos(player.blockPosition());
        data.setOriginalDimension(player.level().dimension().location().toString());
        data.setIpAddress(normalizeIp(player.getIpAddress()));

        queue.put(player.getUUID(), data);

        int bet = getBetAmount(tier);
        player.sendSystemMessage(Component.literal("§aJoined " + getCupDisplayName(tier) + " queue! (" + ConfigManager.formatCurrency(bet) + ")"));
        LobbyMenu.refreshAllOpen();

        int required = ConfigManager.getRequiredPlayers(tier);
        if (queue.size() >= required && ConfigManager.autoStartAtMinPlayers && !isLobbyCountdownActive()) {
            startLobbyCountdown(player.server, tier, ConfigManager.lobbyCountdownSeconds);
        }
        return true;
    }

    public static boolean startLobbyCountdown(MinecraftServer server, String tier, int durationSeconds) {
        return startLobbyCountdownInternal(server, tier, durationSeconds, false);
    }

    public static boolean startScheduledLobbyCountdown(MinecraftServer server, String tier, int durationSeconds) {
        return startLobbyCountdownInternal(server, tier, durationSeconds, true);
    }

    private static boolean startLobbyCountdownInternal(MinecraftServer server, String tier, int durationSeconds, boolean allowEmpty) {
        if (server == null || tournamentLocked || tier == null) {
            return false;
        }
        String normalized = tier.toLowerCase();
        Map<UUID, PlayerData> queue = tierQueues.get(normalized);
        if (queue == null || (!allowEmpty && queue.isEmpty())) {
            return false;
        }

        cancelLobbyCountdown();
        lobbyCountdownTier = normalized;
        lobbyCountdownTotalSeconds = Math.max(5, durationSeconds);
        lobbyCountdownSecondsRemaining = lobbyCountdownTotalSeconds;
        scheduledCountdownActive = allowEmpty;
        announcedMilestones.clear();

        updateGlobalLobbyCountdownHud(server);
        maybeAnnounceMilestone(server, lobbyCountdownSecondsRemaining);
        if (allowEmpty && !ConfigManager.lobbyBroadcastMilestones.contains(lobbyCountdownSecondsRemaining)) {
            broadcastLobbyAnnouncement(server, lobbyCountdownSecondsRemaining);
        }
        LobbyMenu.refreshAllOpen();

        int fee = getBetAmount(normalized);
        int startingPot = Math.max(getLobbyPotPreview(), ConfigManager.getRequiredPlayers(normalized) * fee);
        DiscordWebhookService.sendCountdownStarted(
                getCupDisplayName(normalized),
                fee,
                startingPot,
                lobbyCountdownTotalSeconds
        );

        lobbyCountdownTask = ServerTaskScheduler.scheduleRepeating(20, 20, task -> {
            if (tournamentLocked || !normalized.equals(lobbyCountdownTier)) {
                task.cancel();
                lobbyCountdownTask = null;
                return;
            }

            Map<UUID, PlayerData> activeQueue = tierQueues.get(normalized);
            if (!scheduledCountdownActive && (activeQueue == null || activeQueue.isEmpty())) {
                cancelLobbyCountdown();
                TournamentHudManager.clearAll();
                LobbyMenu.refreshAllOpen();
                server.getPlayerList().broadcastSystemMessage(Component.literal("§c[PokeDraft] Lobby countdown cancelled (queue empty)."), false);
                return;
            }

            lobbyCountdownSecondsRemaining = Math.max(0, lobbyCountdownSecondsRemaining - 1);
            if (lobbyCountdownSecondsRemaining <= 0) {
                boolean wasScheduled = scheduledCountdownActive;
                cancelLobbyCountdown();
                int required = ConfigManager.getRequiredPlayers(normalized);
                if (activeQueue == null || activeQueue.isEmpty() || (wasScheduled && activeQueue.size() < required)) {
                    if (activeQueue != null && !activeQueue.isEmpty()) {
                        for (PlayerData queuedData : new ArrayList<>(activeQueue.values())) {
                            refundPlayer(queuedData.getPlayerUUID(), getBetAmount(queuedData.getBetTier()));
                        }
                        activeQueue.clear();
                    }
                    TournamentHudManager.clearAll();
                    LobbyMenu.refreshAllOpen();
                    server.getPlayerList().broadcastSystemMessage(Component.literal("§e[PokeDraft] Scheduled " + getCupDisplayName(normalized) + " cancelled (not enough players joined)."), false);
                    return;
                }
                startTournamentForTier(server.getPlayerList().getPlayers(), normalized);
                return;
            }

            updateGlobalLobbyCountdownHud(server);
            maybeAnnounceMilestone(server, lobbyCountdownSecondsRemaining);
            LobbyMenu.refreshAllOpen();
        });

        return true;
    }

    private static void updateGlobalLobbyCountdownHud(MinecraftServer server) {
        if (server == null || lobbyCountdownTier == null) {
            return;
        }
        TournamentHudManager.showLobbyCountdown(
                getCupDisplayName(lobbyCountdownTier),
                lobbyCountdownSecondsRemaining,
                lobbyCountdownTotalSeconds,
                getLobbyPotPreview(),
                getQueueSize(lobbyCountdownTier),
                server.getPlayerList().getPlayers()
        );
    }

    private static void maybeAnnounceMilestone(MinecraftServer server, int remainingSeconds) {
        if (!ConfigManager.lobbyBroadcastMilestones.contains(remainingSeconds) || !announcedMilestones.add(remainingSeconds)) {
            return;
        }
        broadcastLobbyAnnouncement(server, remainingSeconds);
    }

    private static void broadcastLobbyAnnouncement(MinecraftServer server, int remainingSeconds) {
        String cupName = getCupDisplayName(lobbyCountdownTier);
        int pot = Math.max(getLobbyPotPreview(), ConfigManager.getRequiredPlayers(lobbyCountdownTier) * getBetAmount(lobbyCountdownTier));
        String timeStr = remainingSeconds >= 60 && remainingSeconds % 60 == 0
                ? (remainingSeconds / 60) + "m"
                : remainingSeconds + "s";

        Component announcement = Component.literal("§6§l[PokeDraft] §e" + cupName + " §fstarts in §c" + timeStr
                        + " §7| Est. Pot: §a" + ConfigManager.formatCurrency(pot) + " §7| ")
                .append(Component.literal("§b§l[Click to Join]")
                        .withStyle(Style.EMPTY
                                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/pokedraft"))
                                .withUnderlined(true)));

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(announcement);
            player.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.MASTER, 0.8F, 1.2F);
        }
    }

    private static void cancelLobbyCountdown() {
        if (lobbyCountdownTask != null) {
            lobbyCountdownTask.cancel();
            lobbyCountdownTask = null;
        }
        lobbyCountdownTier = null;
        lobbyCountdownSecondsRemaining = 0;
        lobbyCountdownTotalSeconds = 0;
        scheduledCountdownActive = false;
        announcedMilestones.clear();
    }

    public static boolean leave(ServerPlayer player) {
        UUID uuid = player.getUUID();
        for (Map.Entry<String, Map<UUID, PlayerData>> entry : tierQueues.entrySet()) {
            PlayerData removed = entry.getValue().remove(uuid);
            if (removed != null) {
                int refund = getBetAmount(removed.getBetTier());
                removeDraftConsoleItem(player);
                if (BackupManager.hasActiveBackup(uuid)) {
                    BackupManager.restoreBackup(player);
                }
                refundPlayer(uuid, refund);
                player.sendSystemMessage(Component.literal("§aLeft the " + getCupDisplayName(removed.getBetTier()) + " queue."));
                if (!scheduledCountdownActive && entry.getValue().isEmpty() && entry.getKey().equals(lobbyCountdownTier)) {
                    cancelLobbyCountdown();
                    TournamentHudManager.clearAll();
                }
                LobbyMenu.refreshAllOpen();
                return true;
            }
        }

        if (activeTournamentPlayers.containsKey(uuid)) {
            PlayerData activeData = activeTournamentPlayers.get(uuid);
            PackOpeningMenu.cancelTask(uuid);
            DraftBoardMenu.remove(uuid);
            PackSelectionMenu.remove(uuid);
            TeamPreviewMenu.remove(uuid);
            TacticalTeamMenu.remove(uuid);
            TournamentHudManager.removePlayer(uuid);
            removeDraftConsoleItem(player);
            SafeContainerMenu.markInternalTransition(uuid);
            player.closeContainer();

            player.sendSystemMessage(Component.literal("§c[Tournament] You forfeited the tournament. Entry fees are non-refundable after Draft Phase begins."));

            if (BracketManager.getCurrentRound() > 0 || countdownActive) {
                BracketManager.forfeitActivePlayer(player, activeData);
            } else {
                activeTournamentPlayers.remove(uuid);
                if (BracketManager.isInventorySwapped(uuid) || BackupManager.hasActiveBackup(uuid)) {
                    BracketManager.restoreFromBattle(player, activeData);
                }
                DraftEngine.forfeitSession(uuid);
                MinecraftServer server = player.server != null ? player.server : ServerLifecycleHooks.getCurrentServer();
                if (server != null) {
                    server.getPlayerList().broadcastSystemMessage(Component.literal("§e[Tournament] §c"
                            + player.getName().getString() + " §eforfeited during Draft Phase (fee remains in pot)."), false);
                }
                if (activeTournamentPlayers.isEmpty()) {
                    finishTournamentCleanup();
                }
            }
            return true;
        }

        player.sendSystemMessage(Component.literal("§cYou are not in any tournament queue."));
        return false;
    }

    public static void refundPlayer(UUID uuid, int amount) {
        if (uuid == null || amount <= 0) {
            return;
        }
        EconomyBridge.deposit(uuid, BigDecimal.valueOf(amount)).whenComplete((success, error) -> {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (error != null || !Boolean.TRUE.equals(success)) {
                DatabaseManager.addPendingRefund(uuid, amount);
                return;
            }
            if (server != null) {
                server.execute(() -> {
                    ServerPlayer online = server.getPlayerList().getPlayer(uuid);
                    if (online != null) {
                        online.sendSystemMessage(Component.literal("§aRefunded §e" + ConfigManager.formatCurrency(amount) + " §ato your account."));
                    }
                });
            }
        });
    }

    public static void flushPendingRefunds(ServerPlayer player) {
        int pending = DatabaseManager.consumePendingRefund(player.getUUID());
        if (pending <= 0) {
            return;
        }
        refundPlayer(player.getUUID(), pending);
    }

    public static void forceStartTournament(ServerPlayer admin, String tier) {
        forceStartTournament(admin.createCommandSourceStack(), tier);
    }

    public static void forceStartTournament(CommandSourceStack source, String tier) {
        if (tournamentLocked) {
            source.sendFailure(Component.literal("§cA tournament is already in progress!"));
            return;
        }
        String normalizedTier = tier.toLowerCase();
        Map<UUID, PlayerData> queue = tierQueues.get(normalizedTier);
        if (queue == null || queue.isEmpty()) {
            source.sendFailure(Component.literal("§cNo players in " + tier.toUpperCase() + " queue."));
            return;
        }

        cancelLobbyCountdown();
        startTournamentForTier(source.getServer().getPlayerList().getPlayers(), normalizedTier);
        source.getServer().getPlayerList().broadcastSystemMessage(Component.literal("§a[Tournament] Admin force-started the " + getCupDisplayName(normalizedTier) + " PokeDraft!"), false);
    }

    public static void forceStartCountdown(CommandSourceStack source, String tier, int seconds) {
        if (tournamentLocked) {
            source.sendFailure(Component.literal("§cA tournament is already in progress!"));
            return;
        }
        String normalized = tier.toLowerCase();
        Map<UUID, PlayerData> queue = tierQueues.get(normalized);
        if (queue == null || queue.isEmpty()) {
            source.sendFailure(Component.literal("§cNo players in " + tier.toUpperCase() + " queue."));
            return;
        }
        if (startLobbyCountdown(source.getServer(), normalized, seconds)) {
            source.sendSuccess(() -> Component.literal("§aStarted " + seconds + "s countdown for " + getCupDisplayName(normalized) + "."), true);
        }
    }

    private static void startTournamentForTier(List<ServerPlayer> allPlayers, String tier) {
        cancelLobbyCountdown();
        tournamentLocked = true;
        activeTier = tier;
        Map<UUID, PlayerData> queue = tierQueues.get(tier);

        activeTournamentPlayers.clear();
        int initialTokens = Math.max(0, Math.min(5, ConfigManager.draftRerollTokens));
        for (PlayerData data : queue.values()) {
            data.setRemainingRerollTokens(initialTokens);
            activeTournamentPlayers.put(data.getPlayerUUID(), data);
        }

        int bet = getBetAmount(tier);
        currentPot = activeTournamentPlayers.size() * bet;

        queue.clear();
        LobbyMenu.refreshAllOpen();

        for (ServerPlayer player : allPlayers) {
            PlayerData data = activeTournamentPlayers.get(player.getUUID());
            if (data != null) {
                giveDraftConsoleItem(player);
            }
        }

        DraftEngine.startDraft(activeTournamentPlayers.values(), TournamentManager::onDraftCompleted);

        if (draftUiRefreshTask != null) {
            draftUiRefreshTask.cancel();
        }
        draftUiRefreshTask = ServerTaskScheduler.scheduleRepeating(20, 20, task -> {
            if (!tournamentLocked) {
                task.cancel();
                draftUiRefreshTask = null;
                return;
            }
            for (ServerPlayer player : getOnlineActivePlayers()) {
                DraftSession s = DraftEngine.getSession(player.getUUID());
                if (s != null && !s.isCompleted() && !hasDraftOpenerItem(player)) {
                    giveDraftConsoleItem(player);
                }
            }
            DraftBoardMenu.refreshAllOpen();
            PackSelectionMenu.refreshAllOpen();
            updateDraftHud();
        });

        updateDraftHud();

        for (ServerPlayer player : allPlayers) {
            if (activeTournamentPlayers.containsKey(player.getUUID())) {
                SafeContainerMenu.markInternalTransition(player.getUUID());
                DraftBoardMenu.open(player);
            }
        }
    }

    private static void updateDraftHud() {
        Map<UUID, DraftSession> sessions = DraftEngine.getActiveSessions();
        if (sessions.isEmpty()) {
            return;
        }
        int ready = 0;
        int maxRemainingSeconds = 0;
        for (DraftSession session : sessions.values()) {
            if (session.isCompleted()) {
                ready++;
            } else {
                maxRemainingSeconds = Math.max(maxRemainingSeconds, session.getRemainingTicks() / 20);
            }
        }
        boolean isGrandMasters = "high".equalsIgnoreCase(activeTier);
        TournamentHudManager.showDraftPhase(
                maxRemainingSeconds,
                Math.max(1, ConfigManager.draftTimeoutSeconds),
                ready,
                sessions.size(),
                isGrandMasters,
                getOnlineActivePlayers()
        );
    }

    private static void onDraftCompleted() {
        if (draftUiRefreshTask != null) {
            draftUiRefreshTask.cancel();
            draftUiRefreshTask = null;
        }
        DraftBoardMenu.refreshAllOpen();
        PackSelectionMenu.refreshAllOpen();

        if (!tournamentLocked || countdownActive) {
            return;
        }
        countdownActive = true;
        BracketManager.broadcastTitle("§aAll Drafts Complete!", "Bracket begins in 5 seconds...");

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            for (UUID uuid : activeTournamentPlayers.keySet()) {
                PackOpeningMenu.cancelTask(uuid);
                DraftBoardMenu.remove(uuid);
                PackSelectionMenu.remove(uuid);
                ServerPlayer online = server.getPlayerList().getPlayer(uuid);
                if (online != null) {
                    removeDraftConsoleItem(online);
                    SafeContainerMenu.markInternalTransition(uuid);
                    online.closeContainer();
                }
            }
        }

        BracketManager.startBracket(activeTournamentPlayers.values().stream().toList());
    }

    public static boolean openActiveDraftMenu(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        UUID uuid = player.getUUID();
        DraftSession session = DraftEngine.getSession(uuid);
        if (session == null || !isPlayerInActiveTournament(uuid)) {
            return false;
        }
        PackOpeningMenu.cancelTask(uuid);
        if (session.isCompleted()) {
            SafeContainerMenu.markInternalTransition(uuid);
            DraftBoardMenu.open(player);
            return true;
        }
        if (!session.getCurrentChoices().isEmpty()) {
            SafeContainerMenu.markInternalTransition(uuid);
            PackSelectionMenu.open(player);
        } else {
            SafeContainerMenu.markInternalTransition(uuid);
            DraftBoardMenu.open(player);
        }
        return true;
    }

    public static void notifyManualDraftClose(ServerPlayer player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUUID();
        DraftSession session = DraftEngine.getSession(uuid);
        if (session == null || session.isCompleted() || !isPlayerInActiveTournament(uuid)) {
            return;
        }
        Component prompt = Component.literal("§e[PokeDraft] Draft menu closed. ")
                .append(Component.literal("§a§l[Click to Re-Open Draft]")
                        .withStyle(Style.EMPTY
                                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/pokedraft draft"))
                                .withUnderlined(true)))
                .append(Component.literal(" §7or right-click your Draft Console!"));
        player.sendSystemMessage(prompt);
        player.displayClientMessage(Component.literal("§eDraft paused — run §b/pokedraft draft §eor right-click Draft Console!"), true);
    }

    public static void onPlayerReconnect(ServerPlayer player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUUID();
        PlayerData data = activeTournamentPlayers.get(uuid);
        TournamentHudManager.addPlayer(player);
        DraftSession session = DraftEngine.getSession(uuid);
        if (session != null && !session.isCompleted()) {
            giveDraftConsoleItem(player);
            openActiveDraftMenu(player);
            return;
        }
        BracketManager.onPlayerReconnect(player);
    }

    public static List<String> getStatusLines() {
        List<String> lines = new ArrayList<>();
        if (!tournamentLocked || activeTier == null) {
            lines.add("§6--- PokeDraft Status: §a" + (isLobbyCountdownActive() ? "COUNTDOWN" : "IDLE") + " §6---");
            if (isLobbyCountdownActive()) {
                lines.add("§eStarting: §6" + getCupDisplayName(lobbyCountdownTier) + " §fin §c" + formatTimer(lobbyCountdownSecondsRemaining)
                        + " §7(Pot: §a" + ConfigManager.formatCurrency(getLobbyPotPreview()) + "§7)");
            }
            lines.add("§7Bronze Cup Queue: §b" + getQueueSize("low") + "/" + ConfigManager.lowPlayersRequired + " §7(" + ConfigManager.formatCurrency(ConfigManager.lowBet) + ")");
            lines.add("§7Silver Cup Queue: §b" + getQueueSize("medium") + "/" + ConfigManager.mediumPlayersRequired + " §7(" + ConfigManager.formatCurrency(ConfigManager.mediumBet) + ")");
            lines.add("§7Grand Masters Queue: §b" + getQueueSize("high") + "/" + ConfigManager.highPlayersRequired + " §7(" + ConfigManager.formatCurrency(ConfigManager.highBet) + ")");
            return lines;
        }

        String phase;
        if (BracketManager.getCurrentRound() > 0) {
            phase = BracketManager.isInterRoundActive()
                    ? "Inter-Round (" + BracketManager.getCurrentRoundName() + " next)"
                    : "Round " + BracketManager.getCurrentRound() + " (" + BracketManager.getCurrentRoundName() + ")";
        } else if (countdownActive) {
            phase = "Bracket Starting";
        } else {
            phase = "Draft Phase";
        }

        int remaining = BracketManager.getCurrentRound() > 0
                ? BracketManager.getRemainingCount()
                : activeTournamentPlayers.size();

        lines.add("§6--- PokeDraft Status ---");
        lines.add("§7Cup: §e" + getCupDisplayName(activeTier) + " §8(" + activeTier.toUpperCase() + ")");
        lines.add("§7Phase: §b" + phase);
        lines.add("§7Prize Pool: §a" + ConfigManager.formatCurrency(currentPot));
        lines.add("§7Remaining Players: §f" + remaining);
        return lines;
    }

    public static List<String> getPlayerTeamLines(UUID uuid) {
        List<String> lines = new ArrayList<>();
        DraftSession session = DraftEngine.getSession(uuid);
        PlayerData data = activeTournamentPlayers.get(uuid);
        if (session == null && data == null) {
            lines.add("§cYou do not have an active PokeDraft squad.");
            return lines;
        }

        lines.add("§6--- Your PokeDraft Squad ---");
        if (session != null) {
            Set<String> allSynergies = new LinkedHashSet<>();
            DraftedSlot[] roster = session.getRoster();
            for (int i = 0; i < roster.length; i++) {
                DraftedSlot slot = roster[i];
                if (slot == null || slot.getPokemon() == null) {
                    lines.add("§8" + (i + 1) + ". Empty");
                    continue;
                }
                String leadTag = i == session.getLeadSlot() ? "§e[LEAD] " : "";
                String tierColor = GuiThemeConfig.tierLegacyColor(slot.getEffectiveTier());
                String chem = slot.getChemistryStacks() > 0 ? " §3(▲ +" + slot.getChemistryStacks() + " CHEM)" : "";
                lines.add(leadTag + tierColor + "[" + GuiThemeConfig.tierDisplayName(slot.getEffectiveTier()) + "] §f"
                        + slot.getSpecies().getName() + " §7(" + String.join("/", slot.getTypes()) + ", Gen " + slot.getGeneration() + ")" + chem);
                allSynergies.addAll(slot.getActiveSynergies());
            }
            lines.add(allSynergies.isEmpty()
                    ? "§7Active Chemistry Synergies: §8None"
                    : "§3Active Chemistry Synergies: §b" + String.join(", ", allSynergies));
        } else {
            for (Map.Entry<Integer, Pokemon> entry : data.getLockedPokemon().entrySet()) {
                lines.add("§7" + (entry.getKey() + 1) + ". §f" + PixelmonCompat.getPokemonName(entry.getValue()));
            }
        }
        return lines;
    }

    public static List<String> getChampionSquadWebhookLines(PlayerData champ) {
        if (champ == null) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        DraftSession session = DraftEngine.getSession(champ.getPlayerUUID());
        if (session != null) {
            DraftedSlot[] roster = session.getRoster();
            for (int i = 0; i < roster.length; i++) {
                DraftedSlot slot = roster[i];
                if (slot == null || slot.getPokemon() == null) {
                    continue;
                }
                String tierName = GuiThemeConfig.tierDisplayName(slot.getEffectiveTier());
                String chem = slot.getChemistryStacks() > 0 ? " (+" + slot.getChemistryStacks() + " Chem)" : "";
                lines.add((i + 1) + ". **" + slot.getSpecies().getName() + "** [" + tierName + "]" + chem);
            }
            return lines;
        }
        int idx = 1;
        for (Map.Entry<Integer, Pokemon> entry : champ.getLockedPokemon().entrySet()) {
            if (entry.getValue() != null) {
                lines.add((idx++) + ". **" + PixelmonCompat.getPokemonName(entry.getValue()) + "**");
            }
        }
        return lines;
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            UUID uuid = player.getUUID();
            BracketManager.leaveSpectate(player, true);

            boolean queueChanged = false;
            for (Map.Entry<String, Map<UUID, PlayerData>> entry : tierQueues.entrySet()) {
                PlayerData removed = entry.getValue().remove(uuid);
                if (removed != null) {
                    refundPlayer(uuid, getBetAmount(removed.getBetTier()));
                    queueChanged = true;
                    if (!scheduledCountdownActive && entry.getValue().isEmpty() && entry.getKey().equals(lobbyCountdownTier)) {
                        cancelLobbyCountdown();
                        TournamentHudManager.clearAll();
                    }
                }
            }
            if (queueChanged) {
                LobbyMenu.refreshAllOpen();
            }

            if (activeTournamentPlayers.containsKey(uuid)) {
                PackOpeningMenu.cancelTask(uuid);
                DraftBoardMenu.remove(uuid);
                PackSelectionMenu.remove(uuid);
                TeamPreviewMenu.remove(uuid);
                TacticalTeamMenu.remove(uuid);
                TournamentHudManager.removePlayer(uuid);
                BracketManager.handleBattleDisconnect(uuid);
            }
        }
    }

    public static void onServerStopping(MinecraftServer server) {
        cancelLobbyCountdown();
        if (draftUiRefreshTask != null) {
            draftUiRefreshTask.cancel();
            draftUiRefreshTask = null;
        }

        for (Map<UUID, PlayerData> queue : tierQueues.values()) {
            for (PlayerData data : queue.values()) {
                DatabaseManager.addPendingRefund(data.getPlayerUUID(), getBetAmount(data.getBetTier()));
            }
            queue.clear();
        }

        for (PlayerData data : activeTournamentPlayers.values()) {
            UUID uuid = data.getPlayerUUID();
            PackOpeningMenu.cancelTask(uuid);
            DraftBoardMenu.remove(uuid);
            PackSelectionMenu.remove(uuid);
            TeamPreviewMenu.remove(uuid);
            TacticalTeamMenu.remove(uuid);
            DatabaseManager.addPendingRefund(uuid, getBetAmount(data.getBetTier()));
            if (server != null) {
                ServerPlayer online = server.getPlayerList().getPlayer(uuid);
                if (online != null) {
                    PixelmonCompat.clearPlayerBattleState(online);
                    PixelmonCompat.resetPlayerCameraAndState(online, BracketManager.isSpectating(uuid));
                    SafeContainerMenu.markInternalTransition(uuid);
                    online.closeContainer();
                    removeDraftConsoleItem(online);
                    if (BracketManager.isInventorySwapped(uuid) || BackupManager.hasActiveBackup(uuid)) {
                        BracketManager.restoreFromBattle(online, data, false);
                    }
                }
            }
        }

        BracketManager.forceEndAllActiveBattles(server);
        TournamentHudManager.clearAll();
        BracketManager.restoreAllSpectators(server);
        BracketManager.clearActiveBattles();
        DraftEngine.clearAll();
        activeTournamentPlayers.clear();
        pendingPayments.clear();
        draftConsoleSlots.clear();
        tournamentLocked = false;
        countdownActive = false;
        activeTier = null;
        currentPot = 0;
    }

    public static void finishTournamentCleanup() {
        cancelLobbyCountdown();
        if (draftUiRefreshTask != null) {
            draftUiRefreshTask.cancel();
            draftUiRefreshTask = null;
        }

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        for (PlayerData data : new ArrayList<>(activeTournamentPlayers.values())) {
            UUID uuid = data.getPlayerUUID();
            PackOpeningMenu.cancelTask(uuid);
            DraftBoardMenu.remove(uuid);
            PackSelectionMenu.remove(uuid);
            TeamPreviewMenu.remove(uuid);
            TacticalTeamMenu.remove(uuid);
            if (server != null) {
                ServerPlayer online = server.getPlayerList().getPlayer(uuid);
                if (online != null) {
                    PixelmonCompat.clearPlayerBattleState(online);
                    PixelmonCompat.resetPlayerCameraAndState(online, BracketManager.isSpectating(uuid));
                    SafeContainerMenu.markInternalTransition(uuid);
                    online.closeContainer();
                    removeDraftConsoleItem(online);
                    if (BracketManager.isInventorySwapped(uuid) || BackupManager.hasActiveBackup(uuid)) {
                        BracketManager.restoreFromBattle(online, data, false);
                    }
                }
            }
        }

        TournamentHudManager.clearAll();
        BracketManager.restoreAllSpectators(server);
        BracketManager.clearActiveBattles();
        DraftEngine.clearAll();
        activeTournamentPlayers.clear();
        pendingPayments.clear();
        draftConsoleSlots.clear();
        tournamentLocked = false;
        countdownActive = false;
        activeTier = null;
        currentPot = 0;
        TournamentScheduler.resetIntervalBaseline();
        LobbyMenu.refreshAllOpen();
    }

    public static void hardReset() {
        cancelLobbyCountdown();
        if (draftUiRefreshTask != null) {
            draftUiRefreshTask.cancel();
            draftUiRefreshTask = null;
        }

        for (Map<UUID, PlayerData> queue : tierQueues.values()) {
            for (PlayerData data : queue.values()) {
                refundPlayer(data.getPlayerUUID(), getBetAmount(data.getBetTier()));
            }
            queue.clear();
        }

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        BracketManager.forceEndAllActiveBattles(server);
        for (PlayerData data : new ArrayList<>(activeTournamentPlayers.values())) {
            UUID uuid = data.getPlayerUUID();
            PackOpeningMenu.cancelTask(uuid);
            DraftBoardMenu.remove(uuid);
            PackSelectionMenu.remove(uuid);
            TeamPreviewMenu.remove(uuid);
            TacticalTeamMenu.remove(uuid);
            refundPlayer(uuid, getBetAmount(data.getBetTier()));
            if (server != null) {
                ServerPlayer online = server.getPlayerList().getPlayer(uuid);
                if (online != null) {
                    PixelmonCompat.clearPlayerBattleState(online);
                    PixelmonCompat.resetPlayerCameraAndState(online, BracketManager.isSpectating(uuid));
                    SafeContainerMenu.markInternalTransition(uuid);
                    online.closeContainer();
                    removeDraftConsoleItem(online);
                    if (BracketManager.isInventorySwapped(uuid) || BackupManager.hasActiveBackup(uuid)) {
                        BracketManager.restoreFromBattle(online, data, true);
                    }
                }
            }
        }

        TournamentHudManager.clearAll();
        BracketManager.restoreAllSpectators(server);
        BracketManager.clearActiveBattles();
        DraftEngine.clearAll();
        activeTournamentPlayers.clear();
        pendingPayments.clear();
        draftConsoleSlots.clear();
        tournamentLocked = false;
        countdownActive = false;
        activeTier = null;
        currentPot = 0;
        TournamentScheduler.resetIntervalBaseline();
        LobbyMenu.refreshAllOpen();
    }

    public static boolean adminCancelTournament(CommandSourceStack source) {
        boolean hasQueues = false;
        for (Map<UUID, PlayerData> q : tierQueues.values()) {
            if (!q.isEmpty()) {
                hasQueues = true;
                break;
            }
        }
        if (!tournamentLocked && !isLobbyCountdownActive() && activeTournamentPlayers.isEmpty() && !hasQueues) {
            if (source != null) {
                source.sendSuccess(() -> Component.literal("§7[PokeDraft] No active countdown, draft, queue, or bracket is currently running."), false);
            }
            return false;
        }
        hardReset();
        MinecraftServer server = source != null && source.getServer() != null
                ? source.getServer()
                : ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            server.getPlayerList().broadcastSystemMessage(
                    Component.literal("§c[PokeDraft] An administrator cancelled the active tournament. All participants have been restored and refunded."),
                    false
            );
        }
        return true;
    }
}
