package com.rarecandy.pokedraft.match;

import com.pixelmonmod.pixelmon.api.battles.BattleResults;
import com.pixelmonmod.pixelmon.api.events.battles.BattleEndEvent;
import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.storage.PlayerPartyStorage;
import com.pixelmonmod.pixelmon.battles.controller.participants.BattleParticipant;
import com.rarecandy.pokedraft.compat.EconomyBridge;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.db.DatabaseManager;
import com.rarecandy.pokedraft.draft.DraftEngine;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import com.rarecandy.pokedraft.gui.TacticalTeamMenu;
import com.rarecandy.pokedraft.gui.TeamPreviewMenu;
import com.rarecandy.pokedraft.gui.TournamentHudManager;
import com.rarecandy.pokedraft.gui.TournamentManager;
import com.rarecandy.pokedraft.integration.DiscordWebhookService;
import com.rarecandy.pokedraft.model.Arena;
import com.rarecandy.pokedraft.model.PlayerData;
import com.rarecandy.pokedraft.util.BackupManager;
import com.rarecandy.pokedraft.util.ServerTaskScheduler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BracketManager {

    public enum MatchState {
        QUEUED,
        WAITING_RECONNECT,
        WAITING_EXTERNAL_PVP,
        PREVIEW,
        COUNTDOWN,
        BATTLE_RETRY,
        IN_BATTLE,
        FINISHED
    }

    public static final class MatchInstance {
        public final int matchId;
        public final PlayerData p1;
        public final PlayerData p2;
        public Arena arena;
        public MatchState state;
        public int stateTicks;
        public boolean p1Ready;
        public boolean p2Ready;
        public int disconnectGraceTicks;
        public int battleTicksRemaining;
        public int battleTotalTicks;
        public boolean resolvedByTimeout;
        public double p1DamageDealt;
        public double p2DamageDealt;
        public ServerBossEvent battleBossBar;
        public final int roundNumber;
        public final int roundSize;

        public MatchInstance(int matchId, PlayerData p1, PlayerData p2, int roundNumber, int roundSize) {
            this.matchId = matchId;
            this.p1 = p1;
            this.p2 = p2;
            this.state = MatchState.QUEUED;
            this.stateTicks = 0;
            this.p1Ready = false;
            this.p2Ready = false;
            this.disconnectGraceTicks = 0;
            this.battleTicksRemaining = 0;
            this.battleTotalTicks = 0;
            this.resolvedByTimeout = false;
            this.p1DamageDealt = 0.0;
            this.p2DamageDealt = 0.0;
            this.battleBossBar = null;
            this.roundNumber = roundNumber;
            this.roundSize = roundSize;
        }
    }

    public record SpectatorReturn(String dimension, double x, double y, double z, float yaw, float pitch, int matchId) {
    }

    private static List<PlayerData> remainingPlayers = new ArrayList<>();
    private static final Queue<MatchInstance> pendingMatches = new ArrayDeque<>();
    private static final Map<Integer, MatchInstance> activeMatches = new LinkedHashMap<>();
    private static final List<UUID> activeBattleUUIDs = new ArrayList<>();
    private static final Set<UUID> swappedInventoryUUIDs = new HashSet<>();
    private static final Set<UUID> pendingPostBattleRestoreUUIDs = ConcurrentHashMap.newKeySet();
    private static final Set<Integer> tearingDownMatchIds = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, ServerTaskScheduler.ScheduledTask> pendingRestoreTasks = new ConcurrentHashMap<>();
    private static final Map<UUID, ServerTaskScheduler.ScheduledTask> pendingCameraPulseTasks = new ConcurrentHashMap<>();
    private static final Map<UUID, SpectatorReturn> activeSpectators = new ConcurrentHashMap<>();
    private static ServerTaskScheduler.ScheduledTask bracketTickTask = null;
    private static int currentRound = 0;
    private static int currentRoundSize = 0;
    private static int currentRoundTotalMatches = 0;
    private static int initialParticipantCount = 0;
    private static PlayerData firstPlaceData = null;
    private static PlayerData secondPlaceData = null;
    private static final List<PlayerData> thirdPlacePlayers = new ArrayList<>();
    private static boolean interRoundActive = false;
    private static int interRoundTicks = 0;
    private static int nextMatchId = 1;
    private static boolean isRegistered = false;

    public static boolean isInBattle(UUID uuid) {
        return activeBattleUUIDs.contains(uuid);
    }

    public static boolean isSpectating(UUID uuid) {
        return uuid != null && activeSpectators.containsKey(uuid);
    }

    public static boolean isInArenaProtection(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        if (pendingPostBattleRestoreUUIDs.contains(uuid)) {
            return true;
        }
        for (MatchInstance match : activeMatches.values()) {
            if ((match.state == MatchState.COUNTDOWN
                    || match.state == MatchState.BATTLE_RETRY
                    || match.state == MatchState.IN_BATTLE)
                    && (match.p1.getPlayerUUID().equals(uuid) || match.p2.getPlayerUUID().equals(uuid))) {
                return true;
            }
        }
        return false;
    }

    public static boolean isInventorySwapped(UUID uuid) {
        return swappedInventoryUUIDs.contains(uuid);
    }

    public static int getCurrentRound() {
        return currentRound;
    }

    public static boolean isInterRoundActive() {
        return interRoundActive;
    }

    public static int getRemainingCount() {
        return remainingPlayers.size();
    }

    public static String getCurrentRoundName() {
        int size = currentRoundSize > 0 ? currentRoundSize : remainingPlayers.size();
        return getRoundName(size);
    }

    public static List<String> getBracketStatusLines() {
        List<String> lines = new ArrayList<>();
        lines.add("§6--- Bracket Status (Round " + currentRound + " - " + getCurrentRoundName() + ") ---");
        if (interRoundActive) {
            lines.add("§eNext round starts in §f" + TournamentManager.formatTimer(Math.max(0, interRoundTicks / 20)));
        }
        for (MatchInstance m : activeMatches.values()) {
            String arenaName = m.arena != null ? m.arena.getName() : "Pending";
            lines.add("§a" + m.p1.getPlayerName() + " §7vs §c" + m.p2.getPlayerName() + " §8[" + m.state.name() + " | " + arenaName + "]");
        }
        for (MatchInstance m : pendingMatches) {
            lines.add("§7" + m.p1.getPlayerName() + " vs " + m.p2.getPlayerName() + " §8[QUEUED]");
        }
        List<String> aliveNames = new ArrayList<>();
        for (PlayerData d : remainingPlayers) {
            aliveNames.add(d.getPlayerName());
        }
        lines.add("§bRemaining (" + aliveNames.size() + "): §f" + String.join(", ", aliveNames));
        return lines;
    }

    public static void startBracket(List<PlayerData> players) {
        if (!isRegistered) {
            PixelmonCompat.registerPixelmonBus(BracketManager.class);
            isRegistered = true;
        }
        clearActiveBattles();
        PixelmonCompat.setBattleDamageTracker(BracketManager::recordBattleDamage);
        remainingPlayers = new ArrayList<>(players);
        initialParticipantCount = remainingPlayers.size();
        firstPlaceData = null;
        secondPlaceData = null;
        thirdPlacePlayers.clear();
        if (initialParticipantCount >= 2) {
            List<Map.Entry<UUID, String>> participantRows = new ArrayList<>();
            for (PlayerData pd : remainingPlayers) {
                participantRows.add(Map.entry(pd.getPlayerUUID(), pd.getPlayerName()));
            }
            DatabaseManager.recordTournamentParticipation(participantRows);
        }
        currentRound = 0;
        interRoundActive = false;
        interRoundTicks = 0;
        nextMatchId = 1;
        startNextRound();
        if (TournamentManager.tournamentLocked) {
            bracketTickTask = ServerTaskScheduler.scheduleRepeating(20, 20, task -> tickBracket());
        }
    }

    private static void recordBattleDamage(UUID attackerUuid, double damage) {
        if (attackerUuid == null || damage <= 0.0) {
            return;
        }
        for (MatchInstance match : activeMatches.values()) {
            if (match.state != MatchState.IN_BATTLE) {
                continue;
            }
            if (match.p1.getPlayerUUID().equals(attackerUuid)) {
                match.p1DamageDealt += damage;
                return;
            }
            if (match.p2.getPlayerUUID().equals(attackerUuid)) {
                match.p2DamageDealt += damage;
                return;
            }
        }
    }

    private static String getRoundName(int roundSize) {
        if (roundSize <= 2) return "Finals";
        if (roundSize <= 4) return "Semifinals";
        if (roundSize <= 8) return "Quarterfinals";
        return "Round of " + roundSize;
    }

    private static void startNextRound() {
        currentRoundSize = remainingPlayers.size();

        if (remainingPlayers.size() <= 1) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (remainingPlayers.size() == 1) {
                PlayerData winner = remainingPlayers.get(0);
                if (firstPlaceData == null) {
                    firstPlaceData = winner;
                }
                ServerPlayer player = server != null ? server.getPlayerList().getPlayer(winner.getPlayerUUID()) : null;
                if (player != null) {
                    broadcastTitle("Tournament Over!", player.getName().getString() + " has won the tournament!");
                    issueItemRewards(player, winner.getBetTier());
                    restoreFromBattle(player, winner);
                }
                swappedInventoryUUIDs.remove(winner.getPlayerUUID());
                TournamentHudManager.removePlayer(winner.getPlayerUUID());
                TournamentManager.activeTournamentPlayers.remove(winner.getPlayerUUID());
            }
            distributePodiumPrizes(server);
            TournamentManager.finishTournamentCleanup();
            return;
        }

        currentRound++;
        pendingMatches.clear();
        activeMatches.clear();
        currentRoundTotalMatches = 0;

        String roundName = getRoundName(currentRoundSize);
        broadcastTitle("Round " + currentRound + "!", roundName);

        for (int i = 0; i < remainingPlayers.size(); i += 2) {
            if (i + 1 < remainingPlayers.size()) {
                MatchInstance match = new MatchInstance(
                        nextMatchId++,
                        remainingPlayers.get(i),
                        remainingPlayers.get(i + 1),
                        currentRound,
                        currentRoundSize
                );
                pendingMatches.add(match);
                currentRoundTotalMatches++;
            } else {
                PlayerData byePlayer = remainingPlayers.get(i);
                MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                ServerPlayer player = server != null ? server.getPlayerList().getPlayer(byePlayer.getPlayerUUID()) : null;
                if (player != null) {
                    sendTitle(player, "Bye Week!", "You automatically advance.", "green");
                }
            }
        }

        assignPendingMatches();
        updateActiveRoundHud();
    }

    private static void assignPendingMatches() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }

        while (!pendingMatches.isEmpty()) {
            Arena arena = getFreeArena();
            if (arena == null) {
                break;
            }
            MatchInstance match = pendingMatches.poll();
            arena.setInUse(true);
            match.arena = arena;
            activeMatches.put(match.matchId, match);

            ServerPlayer sp1 = server.getPlayerList().getPlayer(match.p1.getPlayerUUID());
            ServerPlayer sp2 = server.getPlayerList().getPlayer(match.p2.getPlayerUUID());
            boolean p1Online = sp1 != null && !sp1.hasDisconnected() && sp1.isAlive();
            boolean p2Online = sp2 != null && !sp2.hasDisconnected() && sp2.isAlive();

            if (p1Online && p2Online) {
                enterPreviewState(match, server);
            } else {
                match.state = MatchState.WAITING_RECONNECT;
                match.stateTicks = Math.max(5, ConfigManager.offlineMatchGraceSeconds) * 20;
                notifyWaitingReconnect(match, p1Online, p2Online, sp1, sp2);
            }
        }
    }

    private static void notifyWaitingReconnect(
            MatchInstance match,
            boolean p1Online,
            boolean p2Online,
            ServerPlayer sp1,
            ServerPlayer sp2
    ) {
        int sec = Math.max(0, match.stateTicks / 20);
        if (p1Online && sp1 != null) {
            sp1.sendSystemMessage(Component.literal("§e[Tournament] Waiting for §c" + match.p2.getPlayerName()
                    + " §eto reconnect (" + sec + "s remaining)..."));
        }
        if (p2Online && sp2 != null) {
            sp2.sendSystemMessage(Component.literal("§e[Tournament] Waiting for §c" + match.p1.getPlayerName()
                    + " §eto reconnect (" + sec + "s remaining)..."));
        }
    }

    private static void enterPreviewState(MatchInstance match, MinecraftServer server) {
        match.state = MatchState.PREVIEW;
        match.stateTicks = Math.max(3, ConfigManager.previewSeconds) * 20;
        match.p1Ready = false;
        match.p2Ready = false;
        match.disconnectGraceTicks = 0;
        openPreviewForMatch(match, server);
    }

    private static void openPreviewForMatch(MatchInstance match, MinecraftServer server) {
        ServerPlayer sp1 = server.getPlayerList().getPlayer(match.p1.getPlayerUUID());
        ServerPlayer sp2 = server.getPlayerList().getPlayer(match.p2.getPlayerUUID());
        String roundName = getRoundName(match.roundSize);
        int seconds = Math.max(1, match.stateTicks / 20);

        if (sp1 != null && !sp1.hasDisconnected()) {
            sendTitle(sp1, "Match Paired!", "VS " + match.p2.getPlayerName(), "gold");
            SafeContainerMenu.markInternalTransition(sp1.getUUID());
            TeamPreviewMenu.open(sp1, match.p1, match.p2, roundName, seconds, match.p1Ready, () -> match.p1Ready = true);
        }
        if (sp2 != null && !sp2.hasDisconnected()) {
            sendTitle(sp2, "Match Paired!", "VS " + match.p1.getPlayerName(), "gold");
            SafeContainerMenu.markInternalTransition(sp2.getUUID());
            TeamPreviewMenu.open(sp2, match.p2, match.p1, roundName, seconds, match.p2Ready, () -> match.p2Ready = true);
        }
    }

    public static void onPlayerReconnect(ServerPlayer player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUUID();
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        for (MatchInstance match : activeMatches.values()) {
            if (match.state == MatchState.WAITING_RECONNECT) {
                if (match.p1.getPlayerUUID().equals(uuid) || match.p2.getPlayerUUID().equals(uuid)) {
                    ServerPlayer sp1 = server != null ? server.getPlayerList().getPlayer(match.p1.getPlayerUUID()) : null;
                    ServerPlayer sp2 = server != null ? server.getPlayerList().getPlayer(match.p2.getPlayerUUID()) : null;
                    if (sp1 != null && !sp1.hasDisconnected() && sp2 != null && !sp2.hasDisconnected()) {
                        enterPreviewState(match, server);
                    }
                    return;
                }
            }
            if (match.state == MatchState.PREVIEW) {
                if (match.p1.getPlayerUUID().equals(uuid)) {
                    SafeContainerMenu.markInternalTransition(uuid);
                    TeamPreviewMenu.open(player, match.p1, match.p2, getRoundName(match.roundSize),
                            Math.max(1, match.stateTicks / 20), match.p1Ready, () -> match.p1Ready = true);
                    return;
                }
                if (match.p2.getPlayerUUID().equals(uuid)) {
                    SafeContainerMenu.markInternalTransition(uuid);
                    TeamPreviewMenu.open(player, match.p2, match.p1, getRoundName(match.roundSize),
                            Math.max(1, match.stateTicks / 20), match.p2Ready, () -> match.p2Ready = true);
                    return;
                }
            }
        }
    }

    public static void handleBattleDisconnect(UUID uuid) {
        if (uuid == null) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        for (MatchInstance match : new ArrayList<>(activeMatches.values())) {
            if (match.state != MatchState.IN_BATTLE) {
                continue;
            }
            boolean isP1 = match.p1.getPlayerUUID().equals(uuid);
            boolean isP2 = match.p2.getPlayerUUID().equals(uuid);
            if (!isP1 && !isP2) {
                continue;
            }
            PlayerData winner = isP1 ? match.p2 : match.p1;
            PlayerData loser = isP1 ? match.p1 : match.p2;
            ServerPlayer winnerPlayer = server != null ? server.getPlayerList().getPlayer(winner.getPlayerUUID()) : null;
            ServerPlayer loserPlayer = server != null ? server.getPlayerList().getPlayer(loser.getPlayerUUID()) : null;

            match.resolvedByTimeout = true;
            PixelmonCompat.forceEndBattle(winnerPlayer, loserPlayer);
            if (winnerPlayer != null && !winnerPlayer.hasDisconnected()) {
                completeMatch(match, winner, loser, winnerPlayer, null,
                        "§e[Tournament] " + winner.getPlayerName() + " wins (" + loser.getPlayerName() + " disconnected during battle).");
            } else {
                resolveMatchCancel(match, null, null, server);
            }
            return;
        }
    }

    private static void tickBracket() {
        if (!TournamentManager.tournamentLocked) {
            if (bracketTickTask != null) {
                bracketTickTask.cancel();
                bracketTickTask = null;
            }
            return;
        }

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }

        boolean isGrandMasters = "high".equalsIgnoreCase(TournamentManager.activeTier);
        Collection<ServerPlayer> activePlayers = TournamentManager.getOnlineActivePlayers();

        if (interRoundActive) {
            interRoundTicks = Math.max(0, interRoundTicks - 20);
            String nextRoundName = getRoundName(remainingPlayers.size());
            TournamentHudManager.showInterRound(
                    nextRoundName,
                    interRoundTicks / 20,
                    Math.max(1, ConfigManager.interRoundSeconds),
                    remainingPlayers.size(),
                    isGrandMasters,
                    activePlayers
            );
            if (interRoundTicks <= 0) {
                interRoundActive = false;
                startNextRound();
            }
            return;
        }

        assignPendingMatches();

        for (MatchInstance match : new ArrayList<>(activeMatches.values())) {
            if (match.state == MatchState.FINISHED) {
                continue;
            }
            ServerPlayer sp1 = server.getPlayerList().getPlayer(match.p1.getPlayerUUID());
            ServerPlayer sp2 = server.getPlayerList().getPlayer(match.p2.getPlayerUUID());
            boolean p1Online = sp1 != null && !sp1.hasDisconnected() && sp1.isAlive();
            boolean p2Online = sp2 != null && !sp2.hasDisconnected() && sp2.isAlive();

            if (match.state == MatchState.WAITING_RECONNECT) {
                if (p1Online && p2Online) {
                    enterPreviewState(match, server);
                    continue;
                }
                match.stateTicks = Math.max(0, match.stateTicks - 20);
                if (match.stateTicks <= 0) {
                    if (p1Online != p2Online) {
                        PlayerData winner = p1Online ? match.p1 : match.p2;
                        PlayerData loser = p1Online ? match.p2 : match.p1;
                        ServerPlayer winnerPlayer = p1Online ? sp1 : sp2;
                        completeMatch(match, winner, loser, winnerPlayer, null,
                                "§e[Tournament] " + winner.getPlayerName() + " advances (" + loser.getPlayerName() + " failed to reconnect in time).");
                    } else {
                        resolveMatchCancel(match, sp1, sp2, server);
                    }
                } else if (match.stateTicks % 200 == 0) {
                    notifyWaitingReconnect(match, p1Online, p2Online, sp1, sp2);
                }
            } else if (match.state == MatchState.PREVIEW) {
                if (!p1Online || !p2Online) {
                    handleGraceDisconnect(match, p1Online, p2Online, sp1, sp2, server);
                    continue;
                }
                match.disconnectGraceTicks = 0;

                if (match.p1Ready && match.p2Ready) {
                    tryEnterCountdownOrWaitExternal(match, sp1, sp2, server);
                    continue;
                }

                match.stateTicks = Math.max(0, match.stateTicks - 20);
                if (match.stateTicks <= 0) {
                    tryEnterCountdownOrWaitExternal(match, sp1, sp2, server);
                } else {
                    int sec = match.stateTicks / 20;
                    TeamPreviewMenu.updateCountdown(sp1.getUUID(), sec, match.p1Ready);
                    TeamPreviewMenu.updateCountdown(sp2.getUUID(), sec, match.p2Ready);
                }
            } else if (match.state == MatchState.WAITING_EXTERNAL_PVP) {
                if (!p1Online || !p2Online) {
                    handleGraceDisconnect(match, p1Online, p2Online, sp1, sp2, server);
                    continue;
                }
                match.disconnectGraceTicks = 0;

                PixelmonCompat.PreMatchBattleStatus s1 = PixelmonCompat.preparePlayerForMatch(sp1);
                PixelmonCompat.PreMatchBattleStatus s2 = PixelmonCompat.preparePlayerForMatch(sp2);
                boolean p1Blocked = s1 == PixelmonCompat.PreMatchBattleStatus.BLOCKED_PVP;
                boolean p2Blocked = s2 == PixelmonCompat.PreMatchBattleStatus.BLOCKED_PVP;
                if (!p1Blocked && !p2Blocked) {
                    beginMatchCountdown(match, sp1, sp2);
                    continue;
                }

                match.stateTicks = Math.max(0, match.stateTicks - 20);
                if (match.stateTicks <= 0) {
                    if (p1Blocked && p2Blocked) {
                        resolveMatchCancel(match, sp1, sp2, server);
                    } else if (p1Blocked) {
                        completeMatch(match, match.p2, match.p1, sp2, sp1,
                                "§e[Tournament] " + match.p2.getPlayerName() + " wins by forfeit (" + match.p1.getPlayerName() + " stayed in an external PvP battle).");
                    } else {
                        completeMatch(match, match.p1, match.p2, sp1, sp2,
                                "§e[Tournament] " + match.p1.getPlayerName() + " wins by forfeit (" + match.p2.getPlayerName() + " stayed in an external PvP battle).");
                    }
                } else if (match.stateTicks % 40 == 0) {
                    int remSec = match.stateTicks / 20;
                    if (p1Blocked) {
                        sp1.sendSystemMessage(Component.literal("§c[Tournament] Finish or exit your external PvP battle within " + remSec + "s or forfeit!"));
                    }
                    if (p2Blocked) {
                        sp2.sendSystemMessage(Component.literal("§c[Tournament] Finish or exit your external PvP battle within " + remSec + "s or forfeit!"));
                    }
                }
            } else if (match.state == MatchState.COUNTDOWN) {
                if (!p1Online || !p2Online) {
                    handleGraceDisconnect(match, p1Online, p2Online, sp1, sp2, server);
                    continue;
                }
                match.disconnectGraceTicks = 0;

                match.stateTicks = Math.max(0, match.stateTicks - 20);
                int sec = match.stateTicks / 20;
                if (sec > 0) {
                    String color = sec > 3 ? "red" : (sec > 1 ? "yellow" : "green");
                    sendTitle(sp1, String.valueOf(sec), "Battle in " + sec, color);
                    sendTitle(sp2, String.valueOf(sec), "Battle in " + sec, color);
                    sp1.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 0.7F, 1.0F + (5 - sec) * 0.15F);
                    sp2.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 0.7F, 1.0F + (5 - sec) * 0.15F);
                } else {
                    launchBattle(match, sp1, sp2, server, false);
                }
            } else if (match.state == MatchState.BATTLE_RETRY) {
                if (!p1Online || !p2Online) {
                    handleGraceDisconnect(match, p1Online, p2Online, sp1, sp2, server);
                    continue;
                }
                match.disconnectGraceTicks = 0;
                match.stateTicks = Math.max(0, match.stateTicks - 20);
                if (match.stateTicks <= 0) {
                    launchBattle(match, sp1, sp2, server, true);
                }
            } else if (match.state == MatchState.IN_BATTLE) {
                if (!p1Online || !p2Online) {
                    resolveAbnormalMatch(match, sp1, sp2);
                    continue;
                }

                match.battleTicksRemaining = Math.max(0, match.battleTicksRemaining - 20);
                int sec = match.battleTicksRemaining / 20;
                updateBattleTimerHud(match, sp1, sp2, sec);

                if (sec == 120 || sec == 60 || sec == 10) {
                    Component warn = Component.literal("§c§l[Sudden Death] §e" + sec + " seconds remaining in battle!");
                    sp1.sendSystemMessage(warn);
                    sp2.sendSystemMessage(warn);
                    sp1.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 0.8F, 1.4F);
                    sp2.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 0.8F, 1.4F);
                }

                if (match.battleTicksRemaining <= 0) {
                    resolveSuddenDeathTimeout(match, sp1, sp2, server);
                }
            }
        }

        if (pendingMatches.isEmpty() && activeMatches.isEmpty() && tearingDownMatchIds.isEmpty()) {
            if (remainingPlayers.size() <= 1) {
                startNextRound();
                return;
            }
            interRoundActive = true;
            interRoundTicks = Math.max(1, ConfigManager.interRoundSeconds) * 20;
            String nextRoundName = getRoundName(remainingPlayers.size());
            broadcastTitle("Round " + currentRound + " Complete!", nextRoundName + " starts in " + ConfigManager.interRoundSeconds + "s");
            TournamentHudManager.showInterRound(
                    nextRoundName,
                    interRoundTicks / 20,
                    Math.max(1, ConfigManager.interRoundSeconds),
                    remainingPlayers.size(),
                    isGrandMasters,
                    TournamentManager.getOnlineActivePlayers()
            );
        } else {
            updateActiveRoundHud();
        }
    }

    private static void updateBattleTimerHud(MatchInstance match, ServerPlayer sp1, ServerPlayer sp2, int secLeft) {
        String timeStr = TournamentManager.formatTimer(secLeft);
        boolean urgent = secLeft <= 30;
        int hex = urgent ? 0xF87171 : 0xFBBF24;
        Component barText = Component.literal("⚔ SUDDEN DEATH IN " + timeStr)
                .withStyle(Style.EMPTY.withBold(true).withColor(TextColor.fromRgb(hex)));

        if (match.battleBossBar == null) {
            match.battleBossBar = new ServerBossEvent(barText, BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
        }
        match.battleBossBar.setName(barText);
        match.battleBossBar.setColor(urgent ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW);
        float progress = match.battleTotalTicks > 0
                ? Math.max(0.0F, Math.min(1.0F, match.battleTicksRemaining / (float) match.battleTotalTicks))
                : 1.0F;
        match.battleBossBar.setProgress(progress);
        match.battleBossBar.setVisible(true);

        if (sp1 != null && !match.battleBossBar.getPlayers().contains(sp1)) {
            match.battleBossBar.addPlayer(sp1);
        }
        if (sp2 != null && !match.battleBossBar.getPlayers().contains(sp2)) {
            match.battleBossBar.addPlayer(sp2);
        }

        Component actionText = Component.literal((urgent ? "§c§l" : "§e§l") + "⚔ SUDDEN DEATH IN " + timeStr);
        if (sp1 != null) sp1.displayClientMessage(actionText, true);
        if (sp2 != null) sp2.displayClientMessage(actionText, true);
    }

    private static void clearMatchBossBar(MatchInstance match) {
        if (match != null && match.battleBossBar != null) {
            match.battleBossBar.removeAllPlayers();
            match.battleBossBar.setVisible(false);
            match.battleBossBar = null;
        }
    }

    private static void resolveSuddenDeathTimeout(MatchInstance match, ServerPlayer sp1, ServerPlayer sp2, MinecraftServer server) {
        match.resolvedByTimeout = true;
        PixelmonCompat.BattleStandings standings = PixelmonCompat.recordBattleSnapshot(sp1, sp2);

        boolean p1Wins;
        if (standings.p1Alive() != standings.p2Alive()) {
            p1Wins = standings.p1Alive() > standings.p2Alive();
        } else if (Math.abs(standings.p1HpPercentSum() - standings.p2HpPercentSum()) > 0.01) {
            p1Wins = standings.p1HpPercentSum() > standings.p2HpPercentSum();
        } else {
            p1Wins = match.p1DamageDealt >= match.p2DamageDealt;
        }

        PlayerData winner = p1Wins ? match.p1 : match.p2;
        PlayerData loser = p1Wins ? match.p2 : match.p1;
        ServerPlayer winnerPlayer = p1Wins ? sp1 : sp2;
        ServerPlayer loserPlayer = p1Wins ? sp2 : sp1;
        int wAlive = p1Wins ? standings.p1Alive() : standings.p2Alive();
        int lAlive = p1Wins ? standings.p2Alive() : standings.p1Alive();
        double wHp = p1Wins ? standings.p1HpPercentSum() : standings.p2HpPercentSum();
        double lHp = p1Wins ? standings.p2HpPercentSum() : standings.p1HpPercentSum();

        PixelmonCompat.forceEndBattle(sp1, sp2);

        String breakdown = "§c§lTIME UP! §e" + winner.getPlayerName()
                + " §a(" + wAlive + " alive, " + String.format("%.1f", wHp) + "% HP left) §fdefeats §c"
                + loser.getPlayerName() + " §7(" + lAlive + " alive, " + String.format("%.1f", lHp) + "% HP left)!";

        completeMatch(match, winner, loser, winnerPlayer, loserPlayer, breakdown);
    }

    private static void updateActiveRoundHud() {
        boolean isGrandMasters = "high".equalsIgnoreCase(TournamentManager.activeTier);
        int activeCount = activeMatches.size() + pendingMatches.size();
        TournamentHudManager.showActiveRound(
                currentRound,
                getRoundName(currentRoundSize),
                activeCount,
                Math.max(1, currentRoundTotalMatches),
                isGrandMasters,
                TournamentManager.getOnlineActivePlayers()
        );
    }

    private static void handleGraceDisconnect(
            MatchInstance match,
            boolean p1Online,
            boolean p2Online,
            ServerPlayer sp1,
            ServerPlayer sp2,
            MinecraftServer server
    ) {
        if (!p1Online && !p2Online) {
            resolveMatchCancel(match, sp1, sp2, server);
            return;
        }
        if (match.disconnectGraceTicks <= 0) {
            match.disconnectGraceTicks = Math.max(5, ConfigManager.offlineMatchGraceSeconds) * 20;
            ServerPlayer online = p1Online ? sp1 : sp2;
            String missingName = p1Online ? match.p2.getPlayerName() : match.p1.getPlayerName();
            if (online != null) {
                online.sendSystemMessage(Component.literal("§e[Tournament] Waiting up to "
                        + ConfigManager.offlineMatchGraceSeconds + "s for " + missingName + " to reconnect..."));
            }
            return;
        }

        match.disconnectGraceTicks = Math.max(0, match.disconnectGraceTicks - 20);
        if (match.disconnectGraceTicks <= 0) {
            PlayerData winner = p1Online ? match.p1 : match.p2;
            PlayerData loser = p1Online ? match.p2 : match.p1;
            ServerPlayer loserPlayer = p1Online ? sp2 : sp1;
            ServerPlayer winnerPlayer = p1Online ? sp1 : sp2;
            if (winnerPlayer != null) {
                SafeContainerMenu.markInternalTransition(winnerPlayer.getUUID());
                winnerPlayer.closeContainer();
            }
            completeMatch(match, winner, loser, winnerPlayer, loserPlayer,
                    "§e[Tournament] " + winner.getPlayerName() + " wins by walkover (" + loser.getPlayerName() + " disconnected).");
        }
    }

    private static void tryEnterCountdownOrWaitExternal(MatchInstance match, ServerPlayer sp1, ServerPlayer sp2, MinecraftServer server) {
        TeamPreviewMenu.remove(sp1.getUUID());
        TeamPreviewMenu.remove(sp2.getUUID());
        SafeContainerMenu.markInternalTransition(sp1.getUUID());
        SafeContainerMenu.markInternalTransition(sp2.getUUID());
        sp1.closeContainer();
        sp2.closeContainer();

        PixelmonCompat.PreMatchBattleStatus s1 = PixelmonCompat.preparePlayerForMatch(sp1);
        PixelmonCompat.PreMatchBattleStatus s2 = PixelmonCompat.preparePlayerForMatch(sp2);
        if (s1 == PixelmonCompat.PreMatchBattleStatus.ENDED_NON_PVP) {
            sp1.sendSystemMessage(Component.literal("§e[Tournament] Your wild/NPC battle was ended so your tournament match can start."));
        }
        if (s2 == PixelmonCompat.PreMatchBattleStatus.ENDED_NON_PVP) {
            sp2.sendSystemMessage(Component.literal("§e[Tournament] Your wild/NPC battle was ended so your tournament match can start."));
        }
        boolean p1Blocked = s1 == PixelmonCompat.PreMatchBattleStatus.BLOCKED_PVP;
        boolean p2Blocked = s2 == PixelmonCompat.PreMatchBattleStatus.BLOCKED_PVP;
        if (p1Blocked || p2Blocked) {
            match.state = MatchState.WAITING_EXTERNAL_PVP;
            match.stateTicks = 200;
            if (p1Blocked) {
                sp1.sendSystemMessage(Component.literal("§c[Tournament] Finish or leave your external PvP battle within 10s to start your match!"));
            } else {
                sp1.sendSystemMessage(Component.literal("§e[Tournament] Waiting up to 10s for " + match.p2.getPlayerName() + " to exit an external PvP battle..."));
            }
            if (p2Blocked) {
                sp2.sendSystemMessage(Component.literal("§c[Tournament] Finish or leave your external PvP battle within 10s to start your match!"));
            } else {
                sp2.sendSystemMessage(Component.literal("§e[Tournament] Waiting up to 10s for " + match.p1.getPlayerName() + " to exit an external PvP battle..."));
            }
            return;
        }

        beginMatchCountdown(match, sp1, sp2);
    }

    private static void resetPlayerSafetyState(ServerPlayer player) {
        if (player == null) {
            return;
        }
        player.fallDistance = 0.0F;
        player.clearFire();
        player.setHealth(player.getMaxHealth());
    }

    private static void beginMatchCountdown(MatchInstance match, ServerPlayer sp1, ServerPlayer sp2) {
        TeamPreviewMenu.remove(sp1.getUUID());
        TeamPreviewMenu.remove(sp2.getUUID());
        TacticalTeamMenu.remove(sp1.getUUID());
        TacticalTeamMenu.remove(sp2.getUUID());
        DraftEngine.cancelSlotReroll(sp1.getUUID());
        DraftEngine.cancelSlotReroll(sp2.getUUID());
        SafeContainerMenu.markInternalTransition(sp1.getUUID());
        SafeContainerMenu.markInternalTransition(sp2.getUUID());
        sp1.closeContainer();
        sp2.closeContainer();

        TournamentManager.removeDraftConsoleItem(sp1);
        TournamentManager.removeDraftConsoleItem(sp2);

        swapToTournamentParty(sp1, match.p1);
        swapToTournamentParty(sp2, match.p2);

        if (match.arena != null && sp1.server != null) {
            boolean[] fellBack = new boolean[1];
            ServerLevel level = resolveLevelOrOverworld(sp1.server, match.arena.getDimension(), fellBack);
            if (level != null) {
                if (fellBack[0]) {
                    BlockPos spawn = level.getSharedSpawnPos();
                    sp1.teleportTo(level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
                    sp2.teleportTo(level, spawn.getX() + 10.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
                } else {
                    sp1.teleportTo(level, match.arena.getP1x(), match.arena.getP1y(), match.arena.getP1z(), 0, 0);
                    sp2.teleportTo(level, match.arena.getP2x(), match.arena.getP2y(), match.arena.getP2z(), 0, 0);
                }
                resetPlayerSafetyState(sp1);
                resetPlayerSafetyState(sp2);
            }
        }

        match.state = MatchState.COUNTDOWN;
        match.stateTicks = 100;
        TacticalTeamMenu.refreshAllOpen();
        sendTitle(sp1, "5", "Battle in 5", "red");
        sendTitle(sp2, "5", "Battle in 5", "red");
        sp1.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 0.7F, 1.0F);
        sp2.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 0.7F, 1.0F);
    }

    private static void launchBattle(MatchInstance match, ServerPlayer sp1, ServerPlayer sp2, MinecraftServer server, boolean isRetry) {
        PixelmonCompat.PreMatchBattleStatus s1 = PixelmonCompat.preparePlayerForMatch(sp1);
        PixelmonCompat.PreMatchBattleStatus s2 = PixelmonCompat.preparePlayerForMatch(sp2);
        if (s1 == PixelmonCompat.PreMatchBattleStatus.BLOCKED_PVP || s2 == PixelmonCompat.PreMatchBattleStatus.BLOCKED_PVP) {
            if (!isRetry) {
                match.state = MatchState.BATTLE_RETRY;
                match.stateTicks = 20;
                return;
            }
            resolveMatchCancel(match, sp1, sp2, server);
            return;
        }

        if (!swappedInventoryUUIDs.contains(sp1.getUUID())) {
            swapToTournamentParty(sp1, match.p1);
        }
        if (!swappedInventoryUUIDs.contains(sp2.getUUID())) {
            swapToTournamentParty(sp2, match.p2);
        }

        boolean started = PixelmonCompat.startPvpBattle(sp1, sp2, ConfigManager.battleTurnTimeSeconds);
        if (!started) {
            if (!isRetry) {
                match.state = MatchState.BATTLE_RETRY;
                match.stateTicks = 20;
                sp1.sendSystemMessage(Component.literal("§e[Tournament] Battle initialization delayed — retrying in 1 second..."));
                sp2.sendSystemMessage(Component.literal("§e[Tournament] Battle initialization delayed — retrying in 1 second..."));
            } else {
                sp1.sendSystemMessage(Component.literal("§c[Tournament] Failed to start Pixelmon battle after retry. Safely cancelling match and restoring your party."));
                sp2.sendSystemMessage(Component.literal("§c[Tournament] Failed to start Pixelmon battle after retry. Safely cancelling match and restoring your party."));
                resolveMatchCancel(match, sp1, sp2, server);
            }
            return;
        }

        match.state = MatchState.IN_BATTLE;
        match.stateTicks = 0;
        int maxSec = Math.max(30, ConfigManager.maxBattleDurationSeconds);
        match.battleTotalTicks = maxSec * 20;
        match.battleTicksRemaining = match.battleTotalTicks;
        match.resolvedByTimeout = false;
        match.p1DamageDealt = 0.0;
        match.p2DamageDealt = 0.0;

        activeBattleUUIDs.add(sp1.getUUID());
        activeBattleUUIDs.add(sp2.getUUID());
        updateBattleTimerHud(match, sp1, sp2, maxSec);
    }

    private static Arena getFreeArena() {
        for (Arena arena : ConfigManager.arenas) {
            if (!arena.isInUse()) return arena;
        }
        return null;
    }

    public static void ensurePlayerBackedUp(ServerPlayer player, PlayerData data) {
        if (player == null || data == null) {
            return;
        }
        UUID uuid = player.getUUID();
        if (!BackupManager.hasActiveBackup(uuid)) {
            if (data.getOriginalParty() == null) {
                data.setOriginalPos(player.blockPosition());
                data.setOriginalDimension(player.level().dimension().location().toString());

                HolderLookup.Provider provider = ServerLifecycleHooks.getCurrentServer().registryAccess();
                data.setOriginalParty(PixelmonCompat.savePartyNbt(player, provider));

                ListTag invBackup = new ListTag();
                player.getInventory().save(invBackup);
                data.setOriginalInventory(invBackup);

                PlayerPartyStorage party = PixelmonCompat.getParty(player);
                if (party != null) {
                    for (int i = 0; i < 6; i++) {
                        data.getOriginalPartyMemory()[i] = party.get(i);
                    }
                }
            }
            BackupManager.saveBackup(player);
        }
        swappedInventoryUUIDs.add(uuid);
        player.getInventory().clearContent();
        player.inventoryMenu.broadcastChanges();
    }

    public static void swapToTournamentParty(ServerPlayer player, PlayerData data) {
        if (player == null || data == null) {
            return;
        }
        ensurePlayerBackedUp(player, data);

        Pokemon[] draftedSlots = new Pokemon[6];
        int slot = 0;
        for (Map.Entry<Integer, Pokemon> entry : data.getLockedPokemon().entrySet()) {
            if (slot < 6 && entry.getValue() != null) {
                Pokemon p = entry.getValue();
                p.setLevel(100);
                p.heal();
                draftedSlots[slot] = p;
                slot++;
            }
        }
        PixelmonCompat.swapPartyWithTempPokemon(player, draftedSlots);
        player.getInventory().clearContent();
        player.inventoryMenu.broadcastChanges();
    }

    public static void restorePlayer(ServerPlayer player, PlayerData data) {
        restorePlayer(player, data, false);
    }

    public static void restorePlayer(ServerPlayer player, PlayerData data, boolean scheduleCameraPulse) {
        if (player == null || data == null) return;
        UUID uuid = player.getUUID();
        cancelPendingRestoreTasks(uuid);

        swappedInventoryUUIDs.remove(uuid);
        activeBattleUUIDs.remove(uuid);

        if (data.getOriginalParty() != null) {
            PixelmonCompat.setPartyFromSlots(player, data.getOriginalPartyMemory());
        }

        if (data.getOriginalInventory() != null) {
            player.getInventory().clearContent();
            player.getInventory().load(data.getOriginalInventory());
            player.inventoryMenu.broadcastChanges();
        }

        boolean preserveSpec = isSpectating(uuid);
        PixelmonCompat.resetPlayerCameraAndState(player, preserveSpec);

        if (data.getOriginalPos() != null && data.getOriginalDimension() != null && player.server != null) {
            boolean[] fellBack = new boolean[1];
            ServerLevel level = resolveLevelOrOverworld(player.server, data.getOriginalDimension(), fellBack);
            if (level != null) {
                BlockPos pos = fellBack[0] ? level.getSharedSpawnPos() : data.getOriginalPos();
                player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), player.getXRot());
                resetPlayerSafetyState(player);
            }
        }

        PixelmonCompat.resetPlayerCameraAndState(player, preserveSpec);
        if (scheduleCameraPulse && !player.hasDisconnected()) {
            schedulePostTeleportCameraPulse(uuid);
        } else {
            pendingPostBattleRestoreUUIDs.remove(uuid);
        }
    }

    public static void restoreFromBattle(ServerPlayer player, PlayerData data) {
        restoreFromBattle(player, data, false);
    }

    public static void restoreFromBattle(ServerPlayer player, PlayerData data, boolean scheduleCameraPulse) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUUID();
        swappedInventoryUUIDs.remove(uuid);
        activeBattleUUIDs.remove(uuid);

        if (player.hasDisconnected()) {
            cancelPendingRestoreTasks(uuid);
            pendingPostBattleRestoreUUIDs.remove(uuid);
            return;
        }

        if (data != null && data.getOriginalParty() != null) {
            restorePlayer(player, data, scheduleCameraPulse);
            BackupManager.clearBackupOnline(player);
            clearPerMatchSnapshot(data);
            if (ConfigManager.sendRestoreMessage) {
                player.sendSystemMessage(Component.literal("§aYour pre-tournament inventory, party, and location have been safely restored."));
            }
        } else if (BackupManager.hasActiveBackup(uuid)) {
            cancelPendingRestoreTasks(uuid);
            boolean preserveSpec = isSpectating(uuid);
            PixelmonCompat.resetPlayerCameraAndState(player, preserveSpec);
            BackupManager.restoreBackup(player);
            if (data != null) {
                clearPerMatchSnapshot(data);
            }
            PixelmonCompat.resetPlayerCameraAndState(player, preserveSpec);
            if (scheduleCameraPulse && !player.hasDisconnected()) {
                schedulePostTeleportCameraPulse(uuid);
            } else {
                pendingPostBattleRestoreUUIDs.remove(uuid);
            }
        } else {
            cancelPendingRestoreTasks(uuid);
            PixelmonCompat.resetPlayerCameraAndState(player, isSpectating(uuid));
            pendingPostBattleRestoreUUIDs.remove(uuid);
        }
    }

    private static void cancelPendingRestoreTasks(UUID uuid) {
        if (uuid == null) {
            return;
        }
        ServerTaskScheduler.ScheduledTask restoreTask = pendingRestoreTasks.remove(uuid);
        if (restoreTask != null) {
            restoreTask.cancel();
        }
        ServerTaskScheduler.ScheduledTask pulseTask = pendingCameraPulseTasks.remove(uuid);
        if (pulseTask != null) {
            pulseTask.cancel();
        }
    }

    private static void schedulePostTeleportCameraPulse(UUID uuid) {
        if (uuid == null) {
            return;
        }
        ServerTaskScheduler.ScheduledTask prev = pendingCameraPulseTasks.remove(uuid);
        if (prev != null) {
            prev.cancel();
        }
        pendingPostBattleRestoreUUIDs.add(uuid);
        ServerTaskScheduler.ScheduledTask task = ServerTaskScheduler.scheduleDelayed(5, () -> {
            pendingCameraPulseTasks.remove(uuid);
            pendingPostBattleRestoreUUIDs.remove(uuid);
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server == null) {
                return;
            }
            ServerPlayer online = server.getPlayerList().getPlayer(uuid);
            if (online != null && !online.hasDisconnected()) {
                PixelmonCompat.resetPlayerCameraAndState(online, isSpectating(uuid));
            }
        });
        pendingCameraPulseTasks.put(uuid, task);
    }

    private static void clearPerMatchSnapshot(PlayerData data) {
        if (data == null) {
            return;
        }
        data.setOriginalParty(null);
        data.setOriginalInventory(null);
        data.setOriginalPos(null);
        data.setOriginalDimension(null);
        Arrays.fill(data.getOriginalPartyMemory(), null);
    }

    public static int getDistributablePot(int grossPot, int participantCount) {
        if (grossPot <= 0) {
            return 0;
        }
        if (participantCount <= 1 || ConfigManager.houseCutPercent <= 0.0) {
            return grossPot;
        }
        double clamped = Math.max(0.0, Math.min(50.0, ConfigManager.houseCutPercent));
        int houseFee = (int) Math.floor(grossPot * (clamped / 100.0));
        return Math.max(0, grossPot - houseFee);
    }

    public static double[] getNormalizedPodiumPercentages(int participantCount) {
        double w1 = Math.max(0.0, ConfigManager.firstPlaceCut);
        double w2 = Math.max(0.0, ConfigManager.secondPlaceCut);
        double w3 = Math.max(0.0, ConfigManager.thirdPlaceCut);
        if (participantCount <= 1) {
            return new double[]{100.0, 0.0, 0.0};
        }
        if (participantCount == 2) {
            double total = w1 + w2;
            if (total <= 0.0) {
                return new double[]{100.0, 0.0, 0.0};
            }
            return new double[]{(w1 * 100.0) / total, (w2 * 100.0) / total, 0.0};
        }
        double total = w1 + w2 + w3;
        if (total <= 0.0) {
            return new double[]{100.0, 0.0, 0.0};
        }
        return new double[]{(w1 * 100.0) / total, (w2 * 100.0) / total, (w3 * 100.0) / total};
    }

    public record PodiumPayout(
            int grossPot,
            int houseFee,
            int distributablePot,
            int firstAmount,
            int secondAmount,
            int perThirdAmount,
            int thirdPaidTotal
    ) {
    }

    public static PodiumPayout calculatePodiumPayouts(
            int grossPot,
            int participantCount,
            boolean hasSecond,
            int thirdCount
    ) {
        if (grossPot <= 0) {
            return new PodiumPayout(0, 0, 0, 0, 0, 0, 0);
        }
        if (participantCount <= 1) {
            return new PodiumPayout(grossPot, 0, grossPot, grossPot, 0, 0, 0);
        }

        int distributablePot = getDistributablePot(grossPot, participantCount);
        int houseFee = Math.max(0, grossPot - distributablePot);
        boolean hasThird = thirdCount > 0;

        double w1 = Math.max(0.0, ConfigManager.firstPlaceCut);
        double w2 = hasSecond ? Math.max(0.0, ConfigManager.secondPlaceCut) : 0.0;
        double w3 = hasThird ? Math.max(0.0, ConfigManager.thirdPlaceCut) : 0.0;
        double activeTotal = w1 + w2 + w3;

        int secondAmount = 0;
        int perThirdAmount = 0;
        int thirdPaidTotal = 0;

        if (activeTotal > 0.0) {
            if (hasSecond) {
                secondAmount = (int) Math.floor(distributablePot * (w2 / activeTotal));
            }
            if (hasThird) {
                int thirdPool = (int) Math.floor(distributablePot * (w3 / activeTotal));
                perThirdAmount = thirdPool / thirdCount;
                thirdPaidTotal = perThirdAmount * thirdCount;
            }
        }

        int firstAmount = Math.max(0, distributablePot - secondAmount - thirdPaidTotal);
        return new PodiumPayout(grossPot, houseFee, distributablePot, firstAmount, secondAmount, perThirdAmount, thirdPaidTotal);
    }

    private static void distributePodiumPrizes(MinecraftServer server) {
        int grossPot = TournamentManager.currentPot;
        if (grossPot <= 0 || firstPlaceData == null) {
            return;
        }
        if (initialParticipantCount <= 1) {
            EconomyBridge.deposit(firstPlaceData.getPlayerUUID(), BigDecimal.valueOf(grossPot)).thenAccept(success -> {
                if (Boolean.TRUE.equals(success) && server != null) {
                    server.execute(() -> {
                        ServerPlayer online = server.getPlayerList().getPlayer(firstPlaceData.getPlayerUUID());
                        if (online != null) {
                            online.sendSystemMessage(Component.literal("§aRefunded §e" + ConfigManager.formatCurrency(grossPot) + " §a(single-player queue)."));
                        }
                    });
                }
            });
            return;
        }

        DatabaseManager.recordTournamentWin(firstPlaceData.getPlayerUUID(), firstPlaceData.getPlayerName());

        boolean hasSecond = secondPlaceData != null;
        PodiumPayout payout = calculatePodiumPayouts(grossPot, initialParticipantCount, hasSecond, thirdPlacePlayers.size());
        int houseFee = payout.houseFee();
        int firstAmount = payout.firstAmount();
        int secondAmount = payout.secondAmount();
        int perThirdAmount = payout.perThirdAmount();

        payPlacement(server, firstPlaceData, firstAmount, "1st");
        if (hasSecond && secondAmount > 0) {
            payPlacement(server, secondPlaceData, secondAmount, "2nd");
        }
        List<String> thirdNames = new ArrayList<>();
        if (perThirdAmount > 0) {
            for (PlayerData thirdData : thirdPlacePlayers) {
                thirdNames.add(thirdData.getPlayerName());
                payPlacement(server, thirdData, perThirdAmount, "3rd");
            }
        }

        String cupName = TournamentManager.getCupDisplayName(TournamentManager.activeTier != null ? TournamentManager.activeTier : firstPlaceData.getBetTier());
        if (server != null) {
            StringBuilder summary = new StringBuilder();
            summary.append("§6§l[PokeDraft] §e").append(cupName).append(" Payouts: ");
            summary.append("§61st ").append(firstPlaceData.getPlayerName()).append(" §a(").append(ConfigManager.formatCurrency(firstAmount)).append(")");
            if (hasSecond && secondAmount > 0) {
                summary.append(" §7| §f2nd ").append(secondPlaceData.getPlayerName()).append(" §a(").append(ConfigManager.formatCurrency(secondAmount)).append(")");
            }
            if (!thirdNames.isEmpty() && perThirdAmount > 0) {
                summary.append(" §7| §c3rd ").append(String.join(", ", thirdNames)).append(" §a(").append(ConfigManager.formatCurrency(perThirdAmount)).append(" ea)");
            }
            if (houseFee > 0) {
                summary.append(" §8[House Cut: ").append(ConfigManager.formatCurrency(houseFee)).append("]");
            }
            server.getPlayerList().broadcastSystemMessage(Component.literal(summary.toString()), false);
        }

        DiscordWebhookService.sendTournamentFinished(
                cupName,
                initialParticipantCount,
                firstPlaceData.getPlayerName(),
                firstAmount,
                hasSecond ? secondPlaceData.getPlayerName() : null,
                secondAmount,
                thirdNames,
                perThirdAmount,
                TournamentManager.getChampionSquadWebhookLines(firstPlaceData)
        );
    }

    private static void payPlacement(MinecraftServer server, PlayerData data, int amount, String placementLabel) {
        if (data == null || amount <= 0) {
            return;
        }
        UUID uuid = data.getPlayerUUID();
        EconomyBridge.deposit(uuid, BigDecimal.valueOf(amount)).thenAccept(success -> {
            if (Boolean.TRUE.equals(success)) {
                DatabaseManager.recordEarnings(uuid, data.getPlayerName(), amount);
                if (server != null) {
                    server.execute(() -> {
                        ServerPlayer online = server.getPlayerList().getPlayer(uuid);
                        if (online != null) {
                            online.sendSystemMessage(Component.literal("§aYou received §e" + ConfigManager.formatCurrency(amount) + " §afor placing §e" + placementLabel + "§a!"));
                        }
                    });
                }
            }
        });
    }

    public static boolean spectateMatch(ServerPlayer spectator, String targetPlayerName) {
        if (spectator == null) {
            return false;
        }
        UUID specUuid = spectator.getUUID();
        if (isInArenaProtection(specUuid) || isInBattle(specUuid) || BackupManager.isPlayerSwapped(specUuid)) {
            spectator.sendSystemMessage(Component.literal("§cYou cannot spectate while participating in an active match countdown or battle!"));
            return false;
        }
        com.rarecandy.pokedraft.draft.DraftSession draftSession = com.rarecandy.pokedraft.draft.DraftEngine.getSession(specUuid);
        if (draftSession != null && !draftSession.isCompleted() && TournamentManager.isPlayerInActiveTournament(specUuid)) {
            spectator.sendSystemMessage(Component.literal("§cFinish your active draft before spectating another match!"));
            return false;
        }

        MatchInstance chosen = null;
        for (MatchInstance match : activeMatches.values()) {
            if (match.state == MatchState.FINISHED || match.arena == null) {
                continue;
            }
            if (targetPlayerName != null && !targetPlayerName.isBlank()) {
                if (match.p1.getPlayerName().equalsIgnoreCase(targetPlayerName) || match.p2.getPlayerName().equalsIgnoreCase(targetPlayerName)) {
                    chosen = match;
                    break;
                }
            } else if (match.state == MatchState.IN_BATTLE || match.state == MatchState.COUNTDOWN || match.state == MatchState.BATTLE_RETRY) {
                chosen = match;
                break;
            } else if (chosen == null) {
                chosen = match;
            }
        }

        if (chosen == null) {
            String msg = (targetPlayerName != null && !targetPlayerName.isBlank())
                    ? "§cNo active match found for player '" + targetPlayerName + "'."
                    : "§7There are no active matches to spectate right now.";
            spectator.sendSystemMessage(Component.literal(msg));
            return false;
        }
        if (chosen.arena == null || !chosen.arena.hasSpec()) {
            String arenaName = chosen.arena != null ? chosen.arena.getName() : "this arena";
            spectator.sendSystemMessage(Component.literal("§cArena '" + arenaName + "' does not have a spectator point configured (/pd setarena <name> spec)."));
            return false;
        }
        boolean[] fellBack = new boolean[1];
        ServerLevel level = spectator.server != null
                ? resolveLevelOrOverworld(spectator.server, chosen.arena.getDimension(), fellBack)
                : null;
        if (level == null) {
            spectator.sendSystemMessage(Component.literal("§cCould not resolve spectator dimension."));
            return false;
        }

        SpectatorReturn existing = activeSpectators.get(specUuid);
        if (existing == null) {
            activeSpectators.put(specUuid, new SpectatorReturn(
                    spectator.level().dimension().location().toString(),
                    spectator.getX(),
                    spectator.getY(),
                    spectator.getZ(),
                    spectator.getYRot(),
                    spectator.getXRot(),
                    chosen.matchId
            ));
        } else {
            activeSpectators.put(specUuid, new SpectatorReturn(
                    existing.dimension(),
                    existing.x(),
                    existing.y(),
                    existing.z(),
                    existing.yaw(),
                    existing.pitch(),
                    chosen.matchId
            ));
        }

        SafeContainerMenu.markInternalTransition(specUuid);
        spectator.closeContainer();
        if (fellBack[0]) {
            BlockPos spawn = level.getSharedSpawnPos();
            spectator.teleportTo(level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, spectator.getYRot(), spectator.getXRot());
        } else {
            spectator.teleportTo(level, chosen.arena.getSpecX(), chosen.arena.getSpecY(), chosen.arena.getSpecZ(), spectator.getYRot(), spectator.getXRot());
        }
        spectator.fallDistance = 0.0F;
        spectator.clearFire();
        spectator.sendSystemMessage(Component.literal("§aSpectating §e" + chosen.p1.getPlayerName() + " §avs §e" + chosen.p2.getPlayerName() + " §7(/pd spectate leave to return)."));
        return true;
    }

    public static boolean leaveSpectate(ServerPlayer spectator, boolean silentIfNotSpectating) {
        if (spectator == null) {
            return false;
        }
        SpectatorReturn ret = activeSpectators.remove(spectator.getUUID());
        if (ret == null) {
            if (!silentIfNotSpectating) {
                spectator.sendSystemMessage(Component.literal("§7You are not currently spectating a match."));
            }
            return false;
        }
        if (spectator.server != null) {
            boolean[] fellBack = new boolean[1];
            ServerLevel level = resolveLevelOrOverworld(spectator.server, ret.dimension(), fellBack);
            if (level != null) {
                if (fellBack[0]) {
                    BlockPos spawn = level.getSharedSpawnPos();
                    spectator.teleportTo(level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, spectator.getYRot(), spectator.getXRot());
                } else {
                    spectator.teleportTo(level, ret.x(), ret.y(), ret.z(), ret.yaw(), ret.pitch());
                }
                spectator.fallDistance = 0.0F;
                spectator.clearFire();
            }
        }
        if (!spectator.hasDisconnected()) {
            spectator.sendSystemMessage(Component.literal("§aReturned from spectating to your previous location."));
        }
        return true;
    }

    private static void restoreSpectatorsForMatch(MinecraftServer server, int matchId) {
        for (Map.Entry<UUID, SpectatorReturn> entry : new ArrayList<>(activeSpectators.entrySet())) {
            if (entry.getValue().matchId() == matchId) {
                ServerPlayer player = server != null ? server.getPlayerList().getPlayer(entry.getKey()) : null;
                if (player != null) {
                    leaveSpectate(player, true);
                } else {
                    activeSpectators.remove(entry.getKey());
                }
            }
        }
    }

    public static void restoreAllSpectators(MinecraftServer server) {
        for (UUID specUuid : new ArrayList<>(activeSpectators.keySet())) {
            ServerPlayer player = server != null ? server.getPlayerList().getPlayer(specUuid) : null;
            if (player != null) {
                leaveSpectate(player, true);
            } else {
                activeSpectators.remove(specUuid);
            }
        }
    }

    private static void issueItemRewards(ServerPlayer player, String tier) {
        List<String> commands = ConfigManager.rewards.get(tier);
        if (commands != null) {
            for (String cmd : commands) {
                String normalized = cmd == null ? "" : cmd.trim();
                if (normalized.toLowerCase(Locale.ROOT).startsWith("give %player% rare_candy")) {
                    normalized = "minecraft:give %player% pixelmon:rare_candy"
                            + normalized.substring("give %player% rare_candy".length());
                }
                if (!normalized.isEmpty()) {
                    String parsed = normalized.replace("%player%", player.getName().getString());
                    player.server.getCommands().performPrefixedCommand(
                            player.server.createCommandSourceStack().withSuppressedOutput(),
                            parsed
                    );
                }
            }
        }
    }

    public static void broadcastTitle(String title, String subtitle) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            sendTitle(player, title, subtitle, "gold");
            player.sendSystemMessage(Component.literal(title + " - " + subtitle));
        }
    }

    private static void sendTitle(ServerPlayer player, String title, String subtitle, String color) {
        if (player == null) return;
        ChatFormatting resolved = ChatFormatting.getByName(color);
        ChatFormatting titleColor = resolved != null ? resolved : ChatFormatting.GOLD;
        Component titleComponent = Component.literal(title != null ? title : "")
                .withStyle(Style.EMPTY.withBold(true).withColor(titleColor));
        Component subtitleComponent = Component.literal(subtitle != null ? subtitle : "")
                .withStyle(Style.EMPTY.withColor(ChatFormatting.WHITE));
        TournamentHudManager.sendTitle(player, titleComponent, subtitleComponent, 10, 70, 20);
    }

    public static boolean adminKick(String targetName) {
        for (Map<UUID, PlayerData> queue : TournamentManager.tierQueues.values()) {
            UUID queuedUUID = null;
            PlayerData queuedData = null;
            for (PlayerData p : queue.values()) {
                if (p.getPlayerName().equalsIgnoreCase(targetName)) {
                    queuedUUID = p.getPlayerUUID();
                    queuedData = p;
                    break;
                }
            }
            if (queuedUUID != null) {
                queue.remove(queuedUUID);
                TournamentManager.refundPlayer(queuedUUID, TournamentManager.getBetAmount(queuedData.getBetTier()));
                return true;
            }
        }

        UUID targetUUID = null;
        PlayerData targetData = null;
        for (PlayerData p : TournamentManager.activeTournamentPlayers.values()) {
            if (p.getPlayerName().equalsIgnoreCase(targetName)) {
                targetUUID = p.getPlayerUUID();
                targetData = p;
                break;
            }
        }
        if (targetUUID == null) return false;

        TournamentManager.refundPlayer(targetUUID, TournamentManager.getBetAmount(targetData.getBetTier()));
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerPlayer kickedPlayer = server != null ? server.getPlayerList().getPlayer(targetUUID) : null;
        forfeitParticipantInternal(targetData, kickedPlayer,
                "§a[Tournament] §e" + targetName + " §awas kicked. The opponent advances!");
        return true;
    }

    public static boolean isPlayerInMatchCountdownOrBattle(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        if (activeBattleUUIDs.contains(uuid)) {
            return true;
        }
        for (MatchInstance match : activeMatches.values()) {
            if (match.state == MatchState.COUNTDOWN || match.state == MatchState.BATTLE_RETRY || match.state == MatchState.IN_BATTLE) {
                if (match.p1.getPlayerUUID().equals(uuid) || match.p2.getPlayerUUID().equals(uuid)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean forfeitActivePlayer(ServerPlayer player, PlayerData targetData) {
        if (targetData == null) {
            return false;
        }
        String name = player != null ? player.getName().getString() : targetData.getPlayerName();
        return forfeitParticipantInternal(targetData, player,
                "§e[Tournament] §c" + name + " §eforfeited (/pd leave). Opponent advances!");
    }

    private static boolean forfeitParticipantInternal(PlayerData targetData, ServerPlayer targetPlayer, String advanceMsg) {
        UUID targetUUID = targetData.getPlayerUUID();
        MatchInstance targetMatch = null;
        PlayerData opponentData = null;
        for (MatchInstance match : activeMatches.values()) {
            if (match.p1.getPlayerUUID().equals(targetUUID)) {
                targetMatch = match;
                opponentData = match.p2;
                break;
            }
            if (match.p2.getPlayerUUID().equals(targetUUID)) {
                targetMatch = match;
                opponentData = match.p1;
                break;
            }
        }

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (targetPlayer == null && server != null) {
            targetPlayer = server.getPlayerList().getPlayer(targetUUID);
        }

        if (targetMatch != null && opponentData != null) {
            ServerPlayer opponentPlayer = server != null ? server.getPlayerList().getPlayer(opponentData.getPlayerUUID()) : null;
            if (targetMatch.state == MatchState.IN_BATTLE || PixelmonCompat.hasActivePixelmonBattle(targetPlayer)) {
                targetMatch.resolvedByTimeout = true;
                PixelmonCompat.forceEndBattle(opponentPlayer, targetPlayer);
            }
            if (targetPlayer != null) {
                PixelmonCompat.clearPlayerBattleState(targetPlayer);
                PixelmonCompat.resetPlayerCameraAndState(targetPlayer, isSpectating(targetPlayer.getUUID()));
            }
            if (opponentPlayer != null) {
                SafeContainerMenu.markInternalTransition(opponentPlayer.getUUID());
                opponentPlayer.closeContainer();
            }
            completeMatch(targetMatch, opponentData, targetData, opponentPlayer, targetPlayer, advanceMsg);
            return true;
        }

        MatchInstance queuedTarget = null;
        PlayerData queuedOpponent = null;
        for (MatchInstance m : pendingMatches) {
            if (m.p1.getPlayerUUID().equals(targetUUID)) {
                queuedTarget = m;
                queuedOpponent = m.p2;
                break;
            }
            if (m.p2.getPlayerUUID().equals(targetUUID)) {
                queuedTarget = m;
                queuedOpponent = m.p1;
                break;
            }
        }
        if (queuedTarget != null) {
            pendingMatches.remove(queuedTarget);
            if (queuedOpponent != null) {
                ServerPlayer opp = server != null ? server.getPlayerList().getPlayer(queuedOpponent.getPlayerUUID()) : null;
                if (opp != null) {
                    opp.sendSystemMessage(Component.literal("§a[Tournament] Your scheduled opponent forfeited; you advance to the next round!"));
                }
            }
        }

        remainingPlayers.removeIf(p -> p.getPlayerUUID().equals(targetUUID));
        TournamentManager.activeTournamentPlayers.remove(targetUUID);
        activeBattleUUIDs.remove(targetUUID);
        TeamPreviewMenu.remove(targetUUID);
        TacticalTeamMenu.remove(targetUUID);
        TournamentHudManager.removePlayer(targetUUID);
        if (targetPlayer != null) {
            PixelmonCompat.clearPlayerBattleState(targetPlayer);
            PixelmonCompat.resetPlayerCameraAndState(targetPlayer, isSpectating(targetUUID));
            SafeContainerMenu.markInternalTransition(targetUUID);
            targetPlayer.closeContainer();
            TournamentManager.removeDraftConsoleItem(targetPlayer);
            restoreFromBattle(targetPlayer, targetData, true);
        } else {
            swappedInventoryUUIDs.remove(targetUUID);
            pendingPostBattleRestoreUUIDs.remove(targetUUID);
        }

        if (currentRound > 0 && pendingMatches.isEmpty() && activeMatches.isEmpty() && tearingDownMatchIds.isEmpty()) {
            assignPendingMatches();
        }
        return true;
    }

    public static void forceEndAllActiveBattles(MinecraftServer server) {
        for (MatchInstance match : new ArrayList<>(activeMatches.values())) {
            match.resolvedByTimeout = true;
            ServerPlayer sp1 = server != null ? server.getPlayerList().getPlayer(match.p1.getPlayerUUID()) : null;
            ServerPlayer sp2 = server != null ? server.getPlayerList().getPlayer(match.p2.getPlayerUUID()) : null;
            PixelmonCompat.forceEndBattle(sp1, sp2);
        }
    }

    private static ServerLevel resolveLevelOrOverworld(MinecraftServer server, String dimensionId, boolean[] fellBackOut) {
        if (server == null) {
            return null;
        }
        ServerLevel level = null;
        if (dimensionId != null && !dimensionId.isEmpty()) {
            ResourceLocation dimLoc = ResourceLocation.tryParse(dimensionId);
            if (dimLoc != null) {
                level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimLoc));
            }
        }
        if (level != null) {
            if (fellBackOut != null && fellBackOut.length > 0) {
                fellBackOut[0] = false;
            }
            return level;
        }
        System.err.println("[PokeDraft] WARNING: Dimension '" + dimensionId + "' is not loaded; falling back to overworld spawn.");
        if (fellBackOut != null && fellBackOut.length > 0) {
            fellBackOut[0] = true;
        }
        return server.overworld();
    }

    public static void clearActiveBattles() {
        if (bracketTickTask != null) {
            bracketTickTask.cancel();
            bracketTickTask = null;
        }
        for (MatchInstance match : activeMatches.values()) {
            clearMatchBossBar(match);
        }
        for (ServerTaskScheduler.ScheduledTask t : pendingRestoreTasks.values()) {
            if (t != null) {
                t.cancel();
            }
        }
        pendingRestoreTasks.clear();
        tearingDownMatchIds.clear();
        PixelmonCompat.setBattleDamageTracker(null);
        pendingMatches.clear();
        activeMatches.clear();
        activeBattleUUIDs.clear();
        swappedInventoryUUIDs.clear();
        remainingPlayers.clear();
        initialParticipantCount = 0;
        firstPlaceData = null;
        secondPlaceData = null;
        thirdPlacePlayers.clear();
        currentRound = 0;
        currentRoundSize = 0;
        currentRoundTotalMatches = 0;
        interRoundActive = false;
        interRoundTicks = 0;
        for (Arena arena : ConfigManager.arenas) {
            arena.setInUse(false);
        }
    }

    @SubscribeEvent
    public static void onBattleEnd(BattleEndEvent event) {
        boolean isTournament = false;
        for (BattleParticipant part : event.getResults().keySet()) {
            if (part.getEntity() instanceof ServerPlayer p && activeBattleUUIDs.contains(p.getUUID())) {
                isTournament = true;
                break;
            }
        }
        if (!isTournament) return;

        for (MatchInstance match : new ArrayList<>(activeMatches.values())) {
            boolean matchFound = false;
            PlayerData winnerData = null;
            PlayerData loserData = null;
            ServerPlayer winnerPlayer = null;
            ServerPlayer loserPlayer = null;

            for (BattleParticipant part : event.getResults().keySet()) {
                if (part.getEntity() instanceof ServerPlayer p) {
                    if (p.getUUID().equals(match.p1.getPlayerUUID()) || p.getUUID().equals(match.p2.getPlayerUUID())) {
                        matchFound = true;
                        BattleResults result = event.getResults().get(part);
                        if (result == BattleResults.VICTORY) {
                            winnerPlayer = p;
                            winnerData = p.getUUID().equals(match.p1.getPlayerUUID()) ? match.p1 : match.p2;
                        } else if (result == BattleResults.DEFEAT || result == BattleResults.FLEE) {
                            loserPlayer = p;
                            loserData = p.getUUID().equals(match.p1.getPlayerUUID()) ? match.p1 : match.p2;
                        }
                    }
                }
            }

            if (matchFound) {
                if (match.resolvedByTimeout || match.state == MatchState.FINISHED) {
                    return;
                }

                MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                ServerPlayer sp1 = server != null ? server.getPlayerList().getPlayer(match.p1.getPlayerUUID()) : null;
                ServerPlayer sp2 = server != null ? server.getPlayerList().getPlayer(match.p2.getPlayerUUID()) : null;

                if (winnerData != null && loserData == null) {
                    loserData = winnerData.getPlayerUUID().equals(match.p1.getPlayerUUID()) ? match.p2 : match.p1;
                    loserPlayer = loserData.getPlayerUUID().equals(match.p1.getPlayerUUID()) ? sp1 : sp2;
                } else if (loserData != null && winnerData == null) {
                    winnerData = loserData.getPlayerUUID().equals(match.p1.getPlayerUUID()) ? match.p2 : match.p1;
                    winnerPlayer = winnerData.getPlayerUUID().equals(match.p1.getPlayerUUID()) ? sp1 : sp2;
                }

                if (winnerData != null && loserData != null) {
                    completeMatch(match, winnerData, loserData, winnerPlayer, loserPlayer, null);
                } else {
                    resolveAbnormalMatch(match, sp1, sp2);
                }
                break;
            }
        }
    }

    private static void completeMatch(
            MatchInstance match,
            PlayerData winnerData,
            PlayerData loserData,
            ServerPlayer winnerPlayer,
            ServerPlayer loserPlayer,
            String broadcastMsg
    ) {
        if (match.state == MatchState.FINISHED) {
            return;
        }
        UUID winnerUuid = winnerData.getPlayerUUID();
        UUID loserUuid = loserData.getPlayerUUID();
        boolean wasBattlePhase = match.state == MatchState.IN_BATTLE
                || match.state == MatchState.COUNTDOWN
                || match.state == MatchState.BATTLE_RETRY
                || activeBattleUUIDs.contains(winnerUuid)
                || activeBattleUUIDs.contains(loserUuid)
                || swappedInventoryUUIDs.contains(winnerUuid)
                || swappedInventoryUUIDs.contains(loserUuid);

        if (wasBattlePhase) {
            pendingPostBattleRestoreUUIDs.add(winnerUuid);
            pendingPostBattleRestoreUUIDs.add(loserUuid);
        }

        match.state = MatchState.FINISHED;
        activeMatches.remove(match.matchId);
        clearMatchBossBar(match);

        activeBattleUUIDs.remove(match.p1.getPlayerUUID());
        activeBattleUUIDs.remove(match.p2.getPlayerUUID());
        TeamPreviewMenu.remove(match.p1.getPlayerUUID());
        TeamPreviewMenu.remove(match.p2.getPlayerUUID());

        MinecraftServer matchServer = ServerLifecycleHooks.getCurrentServer();
        restoreSpectatorsForMatch(matchServer, match.matchId);
        DatabaseManager.recordMatchResult(
                winnerUuid,
                winnerData.getPlayerName(),
                loserUuid,
                loserData.getPlayerName()
        );

        if (match.roundSize == 2) {
            firstPlaceData = winnerData;
            secondPlaceData = loserData;
        } else if (match.roundSize <= 4 && match.roundSize > 2) {
            if (!thirdPlacePlayers.contains(loserData)) {
                thirdPlacePlayers.add(loserData);
            }
        }

        if (loserPlayer != null) {
            SafeContainerMenu.markInternalTransition(loserUuid);
            loserPlayer.closeContainer();
            TournamentManager.removeDraftConsoleItem(loserPlayer);
        }

        remainingPlayers.remove(loserData);
        TournamentHudManager.removePlayer(loserUuid);
        TournamentManager.activeTournamentPlayers.remove(loserUuid);

        if (winnerPlayer != null) {
            SafeContainerMenu.markInternalTransition(winnerUuid);
            winnerPlayer.closeContainer();
        }

        if (broadcastMsg != null && matchServer != null) {
            matchServer.getPlayerList().broadcastSystemMessage(Component.literal(broadcastMsg), false);
        }

        if (!wasBattlePhase) {
            if (match.arena != null) {
                match.arena.setInUse(false);
                match.arena = null;
            }
            if (loserPlayer != null) {
                restoreFromBattle(loserPlayer, loserData, false);
            } else {
                swappedInventoryUUIDs.remove(loserUuid);
            }
            if (winnerPlayer != null) {
                restoreFromBattle(winnerPlayer, winnerData, false);
                winnerPlayer.sendSystemMessage(Component.literal("§aYou won your match and advance to the next round!"));
            } else {
                swappedInventoryUUIDs.remove(winnerUuid);
            }
            assignPendingMatches();
            return;
        }

        Arena heldArena = match.arena;
        match.arena = null;
        scheduleDelayedPostBattleTeardown(match.matchId, heldArena, winnerData, loserData, true);
    }

    private static void scheduleDelayedPostBattleTeardown(
            int matchId,
            Arena heldArena,
            PlayerData firstPlayerData,
            PlayerData secondPlayerData,
            boolean firstPlayerWon
    ) {
        UUID uuid1 = firstPlayerData.getPlayerUUID();
        UUID uuid2 = secondPlayerData.getPlayerUUID();
        tearingDownMatchIds.add(matchId);
        pendingPostBattleRestoreUUIDs.add(uuid1);
        pendingPostBattleRestoreUUIDs.add(uuid2);

        ServerTaskScheduler.ScheduledTask task = ServerTaskScheduler.scheduleDelayed(20, () -> {
            pendingRestoreTasks.remove(uuid1);
            pendingRestoreTasks.remove(uuid2);
            tearingDownMatchIds.remove(matchId);

            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            restoreSingleParticipantAfterDelay(server, secondPlayerData, null);
            restoreSingleParticipantAfterDelay(
                    server,
                    firstPlayerData,
                    firstPlayerWon ? "§aYou won your match and advance to the next round!" : null
            );

            if (heldArena != null) {
                heldArena.setInUse(false);
            }
            if (TournamentManager.tournamentLocked) {
                assignPendingMatches();
            }
        });
        pendingRestoreTasks.put(uuid1, task);
        pendingRestoreTasks.put(uuid2, task);
    }

    private static void restoreSingleParticipantAfterDelay(MinecraftServer server, PlayerData data, String message) {
        if (data == null) {
            return;
        }
        UUID uuid = data.getPlayerUUID();
        ServerPlayer online = server != null ? server.getPlayerList().getPlayer(uuid) : null;
        if (online == null || online.hasDisconnected()) {
            swappedInventoryUUIDs.remove(uuid);
            pendingPostBattleRestoreUUIDs.remove(uuid);
            return;
        }
        if (PixelmonCompat.hasActivePixelmonBattle(online)) {
            PixelmonCompat.clearPlayerBattleState(online);
        }
        SafeContainerMenu.markInternalTransition(uuid);
        online.closeContainer();
        TournamentManager.removeDraftConsoleItem(online);
        restoreFromBattle(online, data, true);
        if (message != null && !message.isEmpty()) {
            online.sendSystemMessage(Component.literal(message));
        }
    }

    private static void resolveAbnormalMatch(MatchInstance match, ServerPlayer sp1, ServerPlayer sp2) {
        boolean p1Online = sp1 != null && !sp1.hasDisconnected() && sp1.isAlive();
        boolean p2Online = sp2 != null && !sp2.hasDisconnected() && sp2.isAlive();

        if (p1Online != p2Online) {
            PlayerData winnerData = p1Online ? match.p1 : match.p2;
            PlayerData loserData = p1Online ? match.p2 : match.p1;
            ServerPlayer winnerPlayer = p1Online ? sp1 : sp2;
            ServerPlayer loserPlayer = p1Online ? sp2 : sp1;
            if (winnerPlayer != null) {
                SafeContainerMenu.markInternalTransition(winnerPlayer.getUUID());
                winnerPlayer.closeContainer();
            }
            completeMatch(match, winnerData, loserData, winnerPlayer, loserPlayer,
                    "§e[Tournament] " + winnerData.getPlayerName() + " advances due to opponent forfeit/disconnect.");
        } else {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            resolveMatchCancel(match, sp1, sp2, server);
        }
    }

    private static void resolveMatchCancel(MatchInstance match, ServerPlayer sp1, ServerPlayer sp2, MinecraftServer server) {
        if (match.state == MatchState.FINISHED) {
            return;
        }
        UUID uuid1 = match.p1.getPlayerUUID();
        UUID uuid2 = match.p2.getPlayerUUID();
        boolean wasBattlePhase = match.state == MatchState.IN_BATTLE
                || match.state == MatchState.COUNTDOWN
                || match.state == MatchState.BATTLE_RETRY
                || activeBattleUUIDs.contains(uuid1)
                || activeBattleUUIDs.contains(uuid2)
                || swappedInventoryUUIDs.contains(uuid1)
                || swappedInventoryUUIDs.contains(uuid2);

        match.state = MatchState.FINISHED;
        activeMatches.remove(match.matchId);
        clearMatchBossBar(match);
        activeBattleUUIDs.remove(uuid1);
        activeBattleUUIDs.remove(uuid2);
        TeamPreviewMenu.remove(uuid1);
        TeamPreviewMenu.remove(uuid2);
        restoreSpectatorsForMatch(server, match.matchId);

        if (sp1 != null) {
            SafeContainerMenu.markInternalTransition(uuid1);
            sp1.closeContainer();
            TournamentManager.removeDraftConsoleItem(sp1);
        }
        if (sp2 != null) {
            SafeContainerMenu.markInternalTransition(uuid2);
            sp2.closeContainer();
            TournamentManager.removeDraftConsoleItem(sp2);
        }

        remainingPlayers.remove(match.p1);
        remainingPlayers.remove(match.p2);
        TournamentHudManager.removePlayer(uuid1);
        TournamentHudManager.removePlayer(uuid2);
        TournamentManager.activeTournamentPlayers.remove(uuid1);
        TournamentManager.activeTournamentPlayers.remove(uuid2);

        if (server != null) {
            server.getPlayerList().broadcastSystemMessage(Component.literal("§c[Tournament] Match cancelled ("
                    + match.p1.getPlayerName() + " vs " + match.p2.getPlayerName() + ")."), false);
        }

        if (!wasBattlePhase) {
            if (match.arena != null) {
                match.arena.setInUse(false);
                match.arena = null;
            }
            if (sp1 != null) {
                restoreFromBattle(sp1, match.p1, false);
            } else {
                swappedInventoryUUIDs.remove(uuid1);
            }
            if (sp2 != null) {
                restoreFromBattle(sp2, match.p2, false);
            } else {
                swappedInventoryUUIDs.remove(uuid2);
            }
            assignPendingMatches();
            return;
        }

        Arena heldArena = match.arena;
        match.arena = null;
        scheduleDelayedPostBattleTeardown(match.matchId, heldArena, match.p1, match.p2, false);
    }
}
