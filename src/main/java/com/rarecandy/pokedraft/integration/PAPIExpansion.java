package com.rarecandy.pokedraft.integration;

import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.db.DatabaseManager;
import com.rarecandy.pokedraft.gui.TournamentManager;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

public class PAPIExpansion extends PlaceholderExpansion {

    @Override
    public String getIdentifier() {
        return "pokedraft";
    }

    @Override
    public String getAuthor() {
        return "RareCandy";
    }

    @Override
    public String getVersion() {
        return "1.0.0";
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (params == null) {
            return null;
        }
        String p = params.toLowerCase();
        String tier = "low";

        if (p.endsWith("_low")) tier = "low";
        else if (p.endsWith("_medium")) tier = "medium";
        else if (p.endsWith("_high")) tier = "high";

        if (p.startsWith("status")) {
            if (p.equals("status")) {
                return TournamentManager.tournamentLocked ? "Running (" + TournamentManager.activeTier + ")" : "Waiting";
            }
            return TournamentManager.tournamentLocked && tier.equals(TournamentManager.activeTier) ? "Running" : "Waiting";
        }

        if (p.startsWith("players_needed")) {
            int needed = ConfigManager.getRequiredPlayers(tier) - TournamentManager.getQueueSize(tier);
            return String.valueOf(Math.max(0, needed));
        }

        if (p.startsWith("players_joined")) {
            return String.valueOf(TournamentManager.getQueueSize(tier));
        }

        if (p.startsWith("top_")) {
            String topResult = resolveTopPlaceholder(p);
            if (topResult != null) {
                return topResult;
            }
        }

        DatabaseManager.PlayerStats stats = player != null ? DatabaseManager.getStats(player.getUniqueId()) : null;
        return switch (p) {
            case "wins" -> String.valueOf(stats != null ? stats.matchesWon() : 0);
            case "losses" -> String.valueOf(stats != null ? stats.matchesLost() : 0);
            case "tournaments_won" -> String.valueOf(stats != null ? stats.tournamentsWon() : 0);
            case "earnings" -> String.valueOf(stats != null ? stats.totalEarnings() : 0L);
            case "streak" -> String.valueOf(stats != null ? stats.currentStreak() : 0);
            case "best_streak" -> String.valueOf(stats != null ? stats.bestStreak() : 0);
            case "elo" -> String.valueOf(stats != null ? stats.elo() : 1000);
            default -> null;
        };
    }

    private String resolveTopPlaceholder(String p) {
        int lastUnderscore = p.lastIndexOf('_');
        if (lastUnderscore < 0 || lastUnderscore + 1 >= p.length()) {
            return null;
        }
        int rank;
        try {
            rank = Integer.parseInt(p.substring(lastUnderscore + 1));
        } catch (NumberFormatException ignored) {
            return null;
        }
        if (rank < 1 || rank > 10) {
            return "";
        }
        String metric = p.substring(0, lastUnderscore);
        DatabaseManager.PlayerStats entry = DatabaseManager.getTopPrimaryEntry(rank);
        return switch (metric) {
            case "top_name" -> entry != null && entry.playerName() != null ? entry.playerName() : "---";
            case "top_wins" -> String.valueOf(entry != null ? entry.matchesWon() : 0);
            case "top_tournaments" -> String.valueOf(entry != null ? entry.tournamentsWon() : 0);
            case "top_elo" -> String.valueOf(entry != null ? entry.elo() : 1000);
            case "top_earnings" -> String.valueOf(entry != null ? entry.totalEarnings() : 0L);
            default -> null;
        };
    }
}
