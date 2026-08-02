package com.rarecandy.rtourna.integration;

import com.rarecandy.rtourna.config.ConfigManager;
import com.rarecandy.rtourna.gui.TournamentManager;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

public class PAPIExpansion extends PlaceholderExpansion {

    @Override
    public String getIdentifier() {
        return "rtourna";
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

        return null;
    }
}