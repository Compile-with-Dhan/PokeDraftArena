package com.rarecandy.pokedraft.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class TournamentHudManager {

    private static final ServerBossEvent BOSS_BAR = new ServerBossEvent(
            Component.literal("PokeDraft Tournament"),
            BossEvent.BossBarColor.BLUE,
            BossEvent.BossBarOverlay.NOTCHED_10
    );

    static {
        BOSS_BAR.setVisible(false);
    }

    private TournamentHudManager() {
    }

    public static void showLobbyCountdown(
            String cupName,
            int secondsLeft,
            int totalSeconds,
            int pot,
            int joinedCount,
            Collection<ServerPlayer> allOnlinePlayers
    ) {
        int clamped = Math.max(0, secondsLeft);
        String text = "⚡ " + cupName + " starts in " + TournamentManager.formatTimer(clamped)
                + " | Pot: " + com.rarecandy.pokedraft.config.ConfigManager.formatCurrency(pot) + " | " + joinedCount + " Joined | /pokedraft";

        BossEvent.BossBarColor color;
        int hex;
        if (clamped <= 15) {
            color = BossEvent.BossBarColor.RED;
            hex = 0xF87171;
        } else if (clamped <= 60) {
            color = BossEvent.BossBarColor.YELLOW;
            hex = 0xFB923C;
        } else {
            color = BossEvent.BossBarColor.BLUE;
            hex = 0xFBBF24;
        }

        Component title = Component.literal(text).withStyle(Style.EMPTY.withBold(true).withColor(TextColor.fromRgb(hex)));
        float progress = totalSeconds > 0 ? Math.max(0.0F, Math.min(1.0F, clamped / (float) totalSeconds)) : 1.0F;
        updateBar(title, color, BossEvent.BossBarOverlay.NOTCHED_10, progress, allOnlinePlayers);
    }

    public static void showDraftPhase(
            int secondsLeft,
            int totalSeconds,
            int readyCount,
            int totalPlayers,
            boolean isGrandMasters,
            Collection<ServerPlayer> players
    ) {
        int clamped = Math.max(0, secondsLeft);
        String text = "Draft Phase | " + TournamentManager.formatTimer(clamped)
                + " left | " + readyCount + "/" + totalPlayers + " Locked";
        BossEvent.BossBarColor color = clamped < 30
                ? BossEvent.BossBarColor.RED
                : (isGrandMasters ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.GREEN);
        int hex = clamped < 30 ? 0xF87171 : (isGrandMasters ? 0xFBBF24 : 0x34D399);
        Component title = Component.literal(text).withStyle(Style.EMPTY.withBold(true).withColor(TextColor.fromRgb(hex)));
        float progress = totalSeconds > 0 ? Math.max(0.0F, Math.min(1.0F, clamped / (float) totalSeconds)) : 1.0F;
        updateBar(title, color, BossEvent.BossBarOverlay.PROGRESS, progress, players);
    }

    public static void showActiveRound(
            int roundNumber,
            String roundName,
            int activeMatches,
            int totalRoundMatches,
            boolean isGrandMasters,
            Collection<ServerPlayer> players
    ) {
        String text = "Round " + roundNumber + " (" + roundName + ") | " + activeMatches + " Match(es) In Progress";
        boolean gold = isGrandMasters || "Finals".equalsIgnoreCase(roundName);
        BossEvent.BossBarColor color = gold ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.BLUE;
        int hex = gold ? 0xFBBF24 : 0x38BDF8;
        Component title = Component.literal(text).withStyle(Style.EMPTY.withBold(true).withColor(TextColor.fromRgb(hex)));
        float progress = totalRoundMatches > 0 ? Math.max(0.0F, Math.min(1.0F, activeMatches / (float) totalRoundMatches)) : 1.0F;
        updateBar(title, color, BossEvent.BossBarOverlay.PROGRESS, progress, players);
    }

    public static void showInterRound(
            String nextRoundName,
            int secondsLeft,
            int totalSeconds,
            int remainingPlayers,
            boolean isGrandMasters,
            Collection<ServerPlayer> players
    ) {
        int clamped = Math.max(0, secondsLeft);
        String text = "Next Round (" + nextRoundName + ") in " + TournamentManager.formatTimer(clamped)
                + " | " + remainingPlayers + " Players Left";
        boolean gold = isGrandMasters || "Finals".equalsIgnoreCase(nextRoundName);
        BossEvent.BossBarColor color = clamped < 5
                ? BossEvent.BossBarColor.YELLOW
                : (gold ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.GREEN);
        int hex = gold ? 0xFBBF24 : 0x34D399;
        Component title = Component.literal(text).withStyle(Style.EMPTY.withBold(true).withColor(TextColor.fromRgb(hex)));
        float progress = totalSeconds > 0 ? Math.max(0.0F, Math.min(1.0F, clamped / (float) totalSeconds)) : 1.0F;
        updateBar(title, color, BossEvent.BossBarOverlay.PROGRESS, progress, players);
    }

    private static void updateBar(
            Component title,
            BossEvent.BossBarColor color,
            BossEvent.BossBarOverlay overlay,
            float progress,
            Collection<ServerPlayer> players
    ) {
        BOSS_BAR.setName(title);
        BOSS_BAR.setColor(color);
        BOSS_BAR.setOverlay(overlay);
        BOSS_BAR.setProgress(progress);
        BOSS_BAR.setVisible(true);
        syncPlayers(players);
    }

    private static void syncPlayers(Collection<ServerPlayer> targetPlayers) {
        Set<UUID> targetIds = new HashSet<>();
        if (targetPlayers != null) {
            for (ServerPlayer player : targetPlayers) {
                if (player != null && !player.hasDisconnected()) {
                    targetIds.add(player.getUUID());
                    if (!BOSS_BAR.getPlayers().contains(player)) {
                        BOSS_BAR.addPlayer(player);
                    }
                }
            }
        }
        for (ServerPlayer current : new ArrayList<>(BOSS_BAR.getPlayers())) {
            if (!targetIds.contains(current.getUUID())) {
                BOSS_BAR.removePlayer(current);
            }
        }
    }

    public static void addPlayer(ServerPlayer player) {
        if (player != null && BOSS_BAR.isVisible() && !BOSS_BAR.getPlayers().contains(player)) {
            BOSS_BAR.addPlayer(player);
        }
    }

    public static void removePlayer(UUID uuid) {
        if (uuid == null) {
            return;
        }
        for (ServerPlayer current : new ArrayList<>(BOSS_BAR.getPlayers())) {
            if (current.getUUID().equals(uuid)) {
                BOSS_BAR.removePlayer(current);
            }
        }
    }

    public static void clearAll() {
        BOSS_BAR.removeAllPlayers();
        BOSS_BAR.setVisible(false);
    }

    public static void sendTitle(ServerPlayer player, Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {
        if (player == null || player.connection == null) {
            return;
        }
        player.connection.send(new ClientboundSetTitlesAnimationPacket(fadeIn, stay, fadeOut));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle != null ? subtitle : Component.empty()));
        player.connection.send(new ClientboundSetTitleTextPacket(title != null ? title : Component.empty()));
    }
}
