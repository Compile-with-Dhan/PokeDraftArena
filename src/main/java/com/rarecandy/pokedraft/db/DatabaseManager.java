package com.rarecandy.pokedraft.db;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.ModPaths;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class DatabaseManager {

    public record PlayerStats(
            UUID uuid,
            String playerName,
            int matchesWon,
            int matchesLost,
            int tournamentsWon,
            int tournamentsPlayed,
            long totalEarnings,
            int currentStreak,
            int bestStreak,
            int elo
    ) {
        public double getWinRatePercent() {
            int total = matchesWon + matchesLost;
            return total <= 0 ? 0.0 : (matchesWon * 100.0) / total;
        }
    }

    private static HikariDataSource dataSource;
    private static ExecutorService statsExecutor;
    private static final Map<UUID, PlayerStats> statsCache = new ConcurrentHashMap<>();
    private static volatile List<PlayerStats> topPrimary = List.of();
    private static volatile List<PlayerStats> topByWins = List.of();
    private static volatile List<PlayerStats> topByTournaments = List.of();
    private static volatile List<PlayerStats> topByElo = List.of();
    private static volatile List<PlayerStats> topByEarnings = List.of();

    public static void init() {
        ModPaths.ensureDirectoriesAndMigrate();
        if (statsExecutor == null || statsExecutor.isShutdown()) {
            statsExecutor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "PokeDraft-Stats");
                t.setDaemon(true);
                return t;
            });
        }

        String configuredUrl = ConfigManager.dbUrl;
        boolean wantsMySql = configuredUrl != null && configuredUrl.startsWith("jdbc:mysql");
        if (wantsMySql) {
            try {
                if (!hasMySqlDriver()) {
                    throw new ClassNotFoundException("MySQL JDBC driver not present");
                }
                HikariConfig config = new HikariConfig();
                config.setJdbcUrl(configuredUrl);
                config.setUsername(ConfigManager.dbUser);
                config.setPassword(ConfigManager.dbPass);
                config.setMaximumPoolSize(10);
                config.setMinimumIdle(2);
                config.setConnectionTimeout(5000);
                config.setIdleTimeout(600000);
                config.setMaxLifetime(1800000);

                dataSource = new HikariDataSource(config);
                createTable();
                loadAllStatsIntoCache();
                return;
            } catch (Exception e) {
                System.out.println("[PokeDraft] MySQL unavailable. Falling back to local SQLite database.");
                if (dataSource != null && !dataSource.isClosed()) {
                    dataSource.close();
                }
            }
        }

        try {
            Class.forName("org.sqlite.JDBC");
            HikariConfig sqliteConfig = new HikariConfig();
            String sqliteUrl = (configuredUrl != null && configuredUrl.startsWith("jdbc:sqlite:"))
                    ? configuredUrl
                    : ModPaths.defaultSqliteUrl();
            sqliteConfig.setJdbcUrl(sqliteUrl);
            sqliteConfig.setDriverClassName("org.sqlite.JDBC");
            sqliteConfig.setMaximumPoolSize(1);
            dataSource = new HikariDataSource(sqliteConfig);
            createTable();
            loadAllStatsIntoCache();
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    public static void init(File ignoredFolder) {
        init();
    }

    public static synchronized void initWithJdbcUrl(String jdbcUrl) {
        close();
        statsCache.clear();
        if (statsExecutor == null || statsExecutor.isShutdown()) {
            statsExecutor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "PokeDraft-Stats");
                t.setDaemon(true);
                return t;
            });
        }
        try {
            Class.forName("org.sqlite.JDBC");
            HikariConfig sqliteConfig = new HikariConfig();
            sqliteConfig.setJdbcUrl(jdbcUrl);
            sqliteConfig.setDriverClassName("org.sqlite.JDBC");
            sqliteConfig.setMaximumPoolSize(1);
            dataSource = new HikariDataSource(sqliteConfig);
            createTable();
            loadAllStatsIntoCache();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to initialize database with URL " + jdbcUrl, ex);
        }
    }

    private static boolean hasMySqlDriver() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            return true;
        } catch (ClassNotFoundException ignored) {
            try {
                Class.forName("com.mysql.jdbc.Driver");
                return true;
            } catch (ClassNotFoundException ignored2) {
                return false;
            }
        }
    }

    private static void createTable() throws SQLException {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            String sql = "CREATE TABLE IF NOT EXISTS tournament_data (" +
                    "uuid VARCHAR(36) NOT NULL," +
                    "bet_tier VARCHAR(10) NOT NULL," +
                    "slot INT NOT NULL," +
                    "pokemon_nbt TEXT NOT NULL," +
                    "PRIMARY KEY (uuid, slot)" +
                    ")";
            stmt.execute(sql);
            String refundSql = "CREATE TABLE IF NOT EXISTS pending_refunds (" +
                    "uuid VARCHAR(36) NOT NULL PRIMARY KEY," +
                    "amount INT NOT NULL" +
                    ")";
            stmt.execute(refundSql);
            String statsSql = "CREATE TABLE IF NOT EXISTS player_stats (" +
                    "uuid VARCHAR(36) PRIMARY KEY," +
                    "player_name VARCHAR(32)," +
                    "matches_won INT DEFAULT 0," +
                    "matches_lost INT DEFAULT 0," +
                    "tournaments_won INT DEFAULT 0," +
                    "tournaments_played INT DEFAULT 0," +
                    "total_earnings BIGINT DEFAULT 0," +
                    "current_streak INT DEFAULT 0," +
                    "best_streak INT DEFAULT 0," +
                    "elo INT DEFAULT 1000" +
                    ")";
            stmt.execute(statsSql);
        }
    }

    private static void loadAllStatsIntoCache() {
        statsCache.clear();
        if (dataSource == null) {
            rebuildTopCaches();
            return;
        }
        String sql = "SELECT uuid, player_name, matches_won, matches_lost, tournaments_won, " +
                "tournaments_played, total_earnings, current_streak, best_streak, elo FROM player_stats";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                try {
                    UUID uuid = UUID.fromString(rs.getString("uuid"));
                    PlayerStats stats = new PlayerStats(
                            uuid,
                            rs.getString("player_name"),
                            rs.getInt("matches_won"),
                            rs.getInt("matches_lost"),
                            rs.getInt("tournaments_won"),
                            rs.getInt("tournaments_played"),
                            rs.getLong("total_earnings"),
                            rs.getInt("current_streak"),
                            rs.getInt("best_streak"),
                            rs.getInt("elo")
                    );
                    statsCache.put(uuid, stats);
                } catch (IllegalArgumentException ignored) {
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        rebuildTopCaches();
    }

    private static void rebuildTopCaches() {
        List<PlayerStats> all = new ArrayList<>(statsCache.values());

        topByWins = sortLimit(all, Comparator.comparingInt(PlayerStats::matchesWon).reversed()
                .thenComparing(Comparator.comparingInt(PlayerStats::elo).reversed())
                .thenComparingInt(PlayerStats::matchesLost));

        topByTournaments = sortLimit(all, Comparator.comparingInt(PlayerStats::tournamentsWon).reversed()
                .thenComparing(Comparator.comparingInt(PlayerStats::matchesWon).reversed())
                .thenComparing(Comparator.comparingInt(PlayerStats::elo).reversed()));

        topByElo = sortLimit(all, Comparator.comparingInt(PlayerStats::elo).reversed()
                .thenComparing(Comparator.comparingInt(PlayerStats::tournamentsWon).reversed())
                .thenComparing(Comparator.comparingInt(PlayerStats::matchesWon).reversed()));

        topByEarnings = sortLimit(all, Comparator.comparingLong(PlayerStats::totalEarnings).reversed()
                .thenComparing(Comparator.comparingInt(PlayerStats::tournamentsWon).reversed())
                .thenComparing(Comparator.comparingInt(PlayerStats::elo).reversed()));

        topPrimary = topByElo;
    }

    private static List<PlayerStats> sortLimit(List<PlayerStats> source, Comparator<PlayerStats> comparator) {
        List<PlayerStats> copy = new ArrayList<>(source);
        copy.sort(comparator);
        if (copy.size() > 10) {
            copy = new ArrayList<>(copy.subList(0, 10));
        }
        return List.copyOf(copy);
    }

    public static PlayerStats getStats(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        return statsCache.get(uuid);
    }

    public static PlayerStats findStatsByName(String playerName) {
        if (playerName == null || playerName.isBlank()) {
            return null;
        }
        String needle = playerName.trim().toLowerCase(Locale.ROOT);
        for (PlayerStats stats : statsCache.values()) {
            if (stats.playerName() != null && stats.playerName().equalsIgnoreCase(needle)) {
                return stats;
            }
        }
        return null;
    }

    public static PlayerStats getTopPrimaryEntry(int rank1Based) {
        int idx = rank1Based - 1;
        List<PlayerStats> snapshot = topPrimary;
        if (idx < 0 || idx >= snapshot.size()) {
            return null;
        }
        return snapshot.get(idx);
    }

    public static List<PlayerStats> getLeaderboard(String category) {
        String key = category == null ? "wins" : category.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "tournaments", "wins_tournaments", "cups" -> topByTournaments;
            case "elo", "rating" -> topByElo;
            case "earnings", "money", "cash" -> topByEarnings;
            default -> topByWins;
        };
    }

    private static PlayerStats defaultStats(UUID uuid, String name) {
        String resolvedName = name != null && !name.isBlank() ? name : uuid.toString().substring(0, 8);
        return new PlayerStats(uuid, resolvedName, 0, 0, 0, 0, 0L, 0, 0, 1000);
    }

    public static synchronized void recordMatchResult(UUID winnerUuid, String winnerName, UUID loserUuid, String loserName) {
        if (winnerUuid == null || loserUuid == null || winnerUuid.equals(loserUuid)) {
            return;
        }
        PlayerStats winnerPrev = statsCache.getOrDefault(winnerUuid, defaultStats(winnerUuid, winnerName));
        PlayerStats loserPrev = statsCache.getOrDefault(loserUuid, defaultStats(loserUuid, loserName));

        double expectedWin = 1.0 / (1.0 + Math.pow(10.0, (loserPrev.elo() - winnerPrev.elo()) / 400.0));
        double expectedLose = 1.0 - expectedWin;
        int newWinnerElo = Math.max(100, (int) Math.round(winnerPrev.elo() + 32.0 * (1.0 - expectedWin)));
        int newLoserElo = Math.max(100, (int) Math.round(loserPrev.elo() + 32.0 * (0.0 - expectedLose)));

        int nextStreak = winnerPrev.currentStreak() + 1;
        int nextBest = Math.max(winnerPrev.bestStreak(), nextStreak);

        PlayerStats winnerNext = new PlayerStats(
                winnerUuid,
                winnerName != null && !winnerName.isBlank() ? winnerName : winnerPrev.playerName(),
                winnerPrev.matchesWon() + 1,
                winnerPrev.matchesLost(),
                winnerPrev.tournamentsWon(),
                winnerPrev.tournamentsPlayed(),
                winnerPrev.totalEarnings(),
                nextStreak,
                nextBest,
                newWinnerElo
        );
        PlayerStats loserNext = new PlayerStats(
                loserUuid,
                loserName != null && !loserName.isBlank() ? loserName : loserPrev.playerName(),
                loserPrev.matchesWon(),
                loserPrev.matchesLost() + 1,
                loserPrev.tournamentsWon(),
                loserPrev.tournamentsPlayed(),
                loserPrev.totalEarnings(),
                0,
                loserPrev.bestStreak(),
                newLoserElo
        );

        statsCache.put(winnerUuid, winnerNext);
        statsCache.put(loserUuid, loserNext);
        rebuildTopCaches();
        enqueueUpsert(List.of(winnerNext, loserNext));
    }

    public static synchronized void recordTournamentParticipation(Collection<Map.Entry<UUID, String>> participants) {
        if (participants == null || participants.isEmpty()) {
            return;
        }
        List<PlayerStats> toSave = new ArrayList<>();
        for (Map.Entry<UUID, String> entry : participants) {
            if (entry.getKey() == null) {
                continue;
            }
            UUID uuid = entry.getKey();
            String name = entry.getValue();
            PlayerStats prev = statsCache.getOrDefault(uuid, defaultStats(uuid, name));
            PlayerStats next = new PlayerStats(
                    uuid,
                    name != null && !name.isBlank() ? name : prev.playerName(),
                    prev.matchesWon(),
                    prev.matchesLost(),
                    prev.tournamentsWon(),
                    prev.tournamentsPlayed() + 1,
                    prev.totalEarnings(),
                    prev.currentStreak(),
                    prev.bestStreak(),
                    prev.elo()
            );
            statsCache.put(uuid, next);
            toSave.add(next);
        }
        if (!toSave.isEmpty()) {
            rebuildTopCaches();
            enqueueUpsert(toSave);
        }
    }

    public static synchronized void recordTournamentWin(UUID winnerUuid, String winnerName) {
        if (winnerUuid == null) {
            return;
        }
        PlayerStats prev = statsCache.getOrDefault(winnerUuid, defaultStats(winnerUuid, winnerName));
        PlayerStats next = new PlayerStats(
                winnerUuid,
                winnerName != null && !winnerName.isBlank() ? winnerName : prev.playerName(),
                prev.matchesWon(),
                prev.matchesLost(),
                prev.tournamentsWon() + 1,
                prev.tournamentsPlayed(),
                prev.totalEarnings(),
                prev.currentStreak(),
                prev.bestStreak(),
                prev.elo()
        );
        statsCache.put(winnerUuid, next);
        rebuildTopCaches();
        enqueueUpsert(List.of(next));
    }

    public static synchronized void recordEarnings(UUID uuid, String playerName, long amount) {
        if (uuid == null || amount <= 0L) {
            return;
        }
        PlayerStats prev = statsCache.getOrDefault(uuid, defaultStats(uuid, playerName));
        PlayerStats next = new PlayerStats(
                uuid,
                playerName != null && !playerName.isBlank() ? playerName : prev.playerName(),
                prev.matchesWon(),
                prev.matchesLost(),
                prev.tournamentsWon(),
                prev.tournamentsPlayed(),
                prev.totalEarnings() + amount,
                prev.currentStreak(),
                prev.bestStreak(),
                prev.elo()
        );
        statsCache.put(uuid, next);
        rebuildTopCaches();
        enqueueUpsert(List.of(next));
    }

    private static void enqueueUpsert(List<PlayerStats> rows) {
        if (dataSource == null || rows.isEmpty()) {
            return;
        }
        Runnable job = () -> writeStatsBatch(rows);
        if (statsExecutor != null && !statsExecutor.isShutdown()) {
            statsExecutor.execute(job);
        } else {
            job.run();
        }
    }

    private static void writeStatsBatch(List<PlayerStats> rows) {
        if (dataSource == null || rows.isEmpty()) {
            return;
        }
        boolean isMySql = dataSource.getJdbcUrl() != null && dataSource.getJdbcUrl().startsWith("jdbc:mysql");
        String sql = isMySql
                ? "INSERT INTO player_stats (uuid, player_name, matches_won, matches_lost, tournaments_won, tournaments_played, total_earnings, current_streak, best_streak, elo) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE " +
                "player_name = VALUES(player_name), matches_won = VALUES(matches_won), matches_lost = VALUES(matches_lost), " +
                "tournaments_won = VALUES(tournaments_won), tournaments_played = VALUES(tournaments_played), " +
                "total_earnings = VALUES(total_earnings), current_streak = VALUES(current_streak), best_streak = VALUES(best_streak), elo = VALUES(elo)"
                : "INSERT INTO player_stats (uuid, player_name, matches_won, matches_lost, tournaments_won, tournaments_played, total_earnings, current_streak, best_streak, elo) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT(uuid) DO UPDATE SET " +
                "player_name = excluded.player_name, matches_won = excluded.matches_won, matches_lost = excluded.matches_lost, " +
                "tournaments_won = excluded.tournaments_won, tournaments_played = excluded.tournaments_played, " +
                "total_earnings = excluded.total_earnings, current_streak = excluded.current_streak, best_streak = excluded.best_streak, elo = excluded.elo";

        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            for (PlayerStats s : rows) {
                pstmt.setString(1, s.uuid().toString());
                pstmt.setString(2, s.playerName());
                pstmt.setInt(3, s.matchesWon());
                pstmt.setInt(4, s.matchesLost());
                pstmt.setInt(5, s.tournamentsWon());
                pstmt.setInt(6, s.tournamentsPlayed());
                pstmt.setLong(7, s.totalEarnings());
                pstmt.setInt(8, s.currentStreak());
                pstmt.setInt(9, s.bestStreak());
                pstmt.setInt(10, s.elo());
                pstmt.addBatch();
            }
            pstmt.executeBatch();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public static void savePlayerPokemon(UUID uuid, String betTier, Map<Integer, Pokemon> pokemonMap) {
        if (dataSource == null) return;

        String sql = "INSERT INTO tournament_data (uuid, bet_tier, slot, pokemon_nbt) VALUES (?, ?, ?, ?) " +
                "ON CONFLICT(uuid, slot) DO UPDATE SET pokemon_nbt = excluded.pokemon_nbt, bet_tier = excluded.bet_tier";

        if (dataSource.getJdbcUrl().startsWith("jdbc:mysql")) {
            sql = "INSERT INTO tournament_data (uuid, bet_tier, slot, pokemon_nbt) VALUES (?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE pokemon_nbt = VALUES(pokemon_nbt), bet_tier = VALUES(bet_tier)";
        }

        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            HolderLookup.Provider provider = ServerLifecycleHooks.getCurrentServer().registryAccess();

            for (Map.Entry<Integer, Pokemon> entry : pokemonMap.entrySet()) {
                pstmt.setString(1, uuid.toString());
                pstmt.setString(2, betTier);
                pstmt.setInt(3, entry.getKey());

                CompoundTag nbt = new CompoundTag();
                entry.getValue().writeToNBT(nbt, provider);
                pstmt.setString(4, nbt.toString());

                pstmt.addBatch();
            }
            pstmt.executeBatch();

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public static void addPendingRefund(UUID uuid, int amount) {
        if (dataSource == null || amount <= 0) return;

        String sql = "INSERT INTO pending_refunds (uuid, amount) VALUES (?, ?) " +
                "ON CONFLICT(uuid) DO UPDATE SET amount = pending_refunds.amount + excluded.amount";

        if (dataSource.getJdbcUrl().startsWith("jdbc:mysql")) {
            sql = "INSERT INTO pending_refunds (uuid, amount) VALUES (?, ?) " +
                    "ON DUPLICATE KEY UPDATE amount = amount + VALUES(amount)";
        }

        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, uuid.toString());
            pstmt.setInt(2, amount);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public static int consumePendingRefund(UUID uuid) {
        if (dataSource == null) return 0;

        String selectSql = "SELECT amount FROM pending_refunds WHERE uuid = ?";
        String deleteSql = "DELETE FROM pending_refunds WHERE uuid = ?";

        try (Connection conn = dataSource.getConnection()) {
            int amount = 0;
            try (PreparedStatement selectStmt = conn.prepareStatement(selectSql)) {
                selectStmt.setString(1, uuid.toString());
                try (ResultSet rs = selectStmt.executeQuery()) {
                    if (rs.next()) {
                        amount = rs.getInt("amount");
                    }
                }
            }
            if (amount > 0) {
                try (PreparedStatement deleteStmt = conn.prepareStatement(deleteSql)) {
                    deleteStmt.setString(1, uuid.toString());
                    deleteStmt.executeUpdate();
                }
            }
            return amount;
        } catch (SQLException e) {
            e.printStackTrace();
            return 0;
        }
    }

    public static void shutdown() {
        close();
    }

    public static void close() {
        if (statsExecutor != null && !statsExecutor.isShutdown()) {
            statsExecutor.shutdown();
            try {
                statsExecutor.awaitTermination(3, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }
}
