package com.rarecandy.pokedraft.match;

import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.gui.TournamentManager;
import com.rarecandy.pokedraft.util.ServerTaskScheduler;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TournamentScheduler {

    private static ServerTaskScheduler.ScheduledTask schedulerTask = null;
    private static long nextIntervalEpochMillis = 0L;
    private static String lastTriggeredDateMinute = "";
    private static int rotationIndex = 0;

    private TournamentScheduler() {
    }

    public static synchronized void start() {
        stop();
        nextIntervalEpochMillis = System.currentTimeMillis() + Math.max(1, ConfigManager.schedulerIntervalMinutes) * 60_000L;
        schedulerTask = ServerTaskScheduler.scheduleRepeating(20, 20, task -> tick());
    }

    public static synchronized void stop() {
        if (schedulerTask != null) {
            schedulerTask.cancel();
            schedulerTask = null;
        }
    }

    public static synchronized void resetIntervalBaseline() {
        nextIntervalEpochMillis = System.currentTimeMillis() + Math.max(1, ConfigManager.schedulerIntervalMinutes) * 60_000L;
    }

    private static void tick() {
        if (!ConfigManager.schedulerEnabled) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || TournamentManager.tournamentLocked || TournamentManager.isLobbyCountdownActive()) {
            return;
        }
        if (server.getPlayerList().getPlayerCount() < Math.max(1, ConfigManager.schedulerMinOnlinePlayers)) {
            return;
        }

        String mode = ConfigManager.schedulerMode != null
                ? ConfigManager.schedulerMode.trim().toLowerCase(Locale.ROOT)
                : "interval";

        if ("fixed_times".equals(mode)) {
            ZoneId zone = parseZoneId(ConfigManager.schedulerTimezone);
            ZonedDateTime nowZdt = ZonedDateTime.now(zone);
            String hhmm = String.format("%02d:%02d", nowZdt.getHour(), nowZdt.getMinute());
            String key = nowZdt.toLocalDate() + " " + hhmm;
            if (matchesFixedTime(hhmm) && !key.equals(lastTriggeredDateMinute)) {
                lastTriggeredDateMinute = key;
                triggerNow(server, false);
            }
        } else {
            long now = System.currentTimeMillis();
            if (nextIntervalEpochMillis <= 0L) {
                resetIntervalBaseline();
                return;
            }
            if (now >= nextIntervalEpochMillis) {
                triggerNow(server, false);
            }
        }
    }

    private static boolean matchesFixedTime(String hhmm) {
        if (ConfigManager.schedulerFixedTimes == null) {
            return false;
        }
        for (String configured : ConfigManager.schedulerFixedTimes) {
            if (configured != null && configured.trim().equals(hhmm)) {
                return true;
            }
        }
        return false;
    }

    private static ZoneId parseZoneId(String raw) {
        if (raw == null || raw.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(raw.trim());
        } catch (Exception ignored) {
            return ZoneOffset.UTC;
        }
    }

    public static String peekNextCup() {
        List<String> rot = ConfigManager.schedulerCupRotation;
        if (rot == null || rot.isEmpty()) {
            return "low";
        }
        String raw = rot.get(Math.floorMod(rotationIndex, rot.size()));
        return normalizeTier(raw);
    }

    private static synchronized String advanceCup() {
        List<String> rot = ConfigManager.schedulerCupRotation;
        if (rot == null || rot.isEmpty()) {
            return "low";
        }
        String cup = normalizeTier(rot.get(Math.floorMod(rotationIndex, rot.size())));
        rotationIndex = (rotationIndex + 1) % rot.size();
        return cup;
    }

    private static String normalizeTier(String raw) {
        if (raw == null) {
            return "low";
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        if ("medium".equals(lower) || "high".equals(lower) || "low".equals(lower)) {
            return lower;
        }
        if ("bronze".equals(lower)) return "low";
        if ("silver".equals(lower)) return "medium";
        if ("masters".equals(lower) || "grand_masters".equals(lower)) return "high";
        return "low";
    }

    public static synchronized boolean triggerNow(MinecraftServer server, boolean manualOverride) {
        if (server == null || TournamentManager.tournamentLocked || TournamentManager.isLobbyCountdownActive()) {
            return false;
        }
        if (!manualOverride) {
            if (!ConfigManager.schedulerEnabled) {
                return false;
            }
            if (server.getPlayerList().getPlayerCount() < Math.max(1, ConfigManager.schedulerMinOnlinePlayers)) {
                return false;
            }
        }
        String tier = advanceCup();
        resetIntervalBaseline();
        return TournamentManager.startScheduledLobbyCountdown(server, tier, ConfigManager.lobbyCountdownSeconds);
    }

    public static synchronized boolean toggleEnabled() {
        ConfigManager.schedulerEnabled = !ConfigManager.schedulerEnabled;
        ConfigManager.saveConfig();
        resetIntervalBaseline();
        return ConfigManager.schedulerEnabled;
    }

    public static List<String> getStatusLines(MinecraftServer server) {
        List<String> lines = new ArrayList<>();
        int online = server != null ? server.getPlayerList().getPlayerCount() : 0;
        lines.add("§6--- PokeDraft Scheduler ---");
        lines.add("§7Enabled: " + (ConfigManager.schedulerEnabled ? "§aON" : "§cOFF"));
        lines.add("§7Mode: §e" + ConfigManager.schedulerMode);
        if ("fixed_times".equalsIgnoreCase(ConfigManager.schedulerMode)) {
            lines.add("§7Fixed Times (" + ConfigManager.schedulerTimezone + "): §f" + String.join(", ", ConfigManager.schedulerFixedTimes));
        } else {
            long remSec = Math.max(0L, (nextIntervalEpochMillis - System.currentTimeMillis()) / 1000L);
            lines.add("§7Interval: §f" + ConfigManager.schedulerIntervalMinutes + "m §7(Next in §e" + TournamentManager.formatTimer((int) remSec) + "§7)");
        }
        lines.add("§7Next Cup: §b" + TournamentManager.getCupDisplayName(peekNextCup()) + " §8(Rotation: " + String.join(", ", ConfigManager.schedulerCupRotation) + ")");
        lines.add("§7Online Players: §f" + online + " / " + ConfigManager.schedulerMinOnlinePlayers + " min");
        return lines;
    }
}
