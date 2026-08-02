package com.rarecandy.rtourna.db;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.rarecandy.rtourna.config.ConfigManager;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;

public class DatabaseManager {

    private static HikariDataSource dataSource;

    public static void init(File modFolder) {
        try {
            HikariConfig config = new HikariConfig();
            config.setJdbcUrl(ConfigManager.dbUrl);
            config.setUsername(ConfigManager.dbUser);
            config.setPassword(ConfigManager.dbPass);
            config.setMaximumPoolSize(10);
            config.setMinimumIdle(2);
            config.setConnectionTimeout(5000);
            config.setIdleTimeout(600000);
            config.setMaxLifetime(1800000);

            dataSource = new HikariDataSource(config);
            createTable();
        } catch (Exception e) {
            System.out.println("[RaffleTournament] MySQL unavailable. Falling back to local SQLite database.");
            if (dataSource != null && !dataSource.isClosed()) dataSource.close();

            try {
                Class.forName("org.sqlite.JDBC");
                HikariConfig sqliteConfig = new HikariConfig();
                File dbFile = new File(modFolder, "database.db");
                sqliteConfig.setJdbcUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
                sqliteConfig.setDriverClassName("org.sqlite.JDBC");
                sqliteConfig.setMaximumPoolSize(1);
                dataSource = new HikariDataSource(sqliteConfig);
                createTable();
            } catch (Exception ex) {
                ex.printStackTrace();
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

    public static void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }
}