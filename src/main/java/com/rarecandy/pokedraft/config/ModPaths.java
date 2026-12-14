package com.rarecandy.pokedraft.config;

import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;
import java.util.stream.Stream;

public final class ModPaths {

    private static volatile boolean initialized = false;

    private ModPaths() {
    }

    private static Path baseConfigDir() {
        try {
            Path dir = FMLPaths.CONFIGDIR.get();
            if (dir != null) {
                return dir;
            }
        } catch (Throwable ignored) {
        }
        return Paths.get("config");
    }

    public static Path rootDir() {
        return baseConfigDir().resolve("pokedraft");
    }

    public static Path mainConfigFile() {
        return rootDir().resolve("pokedraft.yml");
    }

    public static Path guiThemeFile() {
        return rootDir().resolve("gui_theme.json");
    }

    public static Path tierPresetsFile() {
        return rootDir().resolve("tier_presets.json");
    }

    public static Path loadoutsDir() {
        return rootDir().resolve("loadouts");
    }

    public static Path loadoutFile(String tierKey) {
        return loadoutsDir().resolve(tierKey + ".json");
    }

    public static Path dataDir() {
        return rootDir().resolve("data");
    }

    public static Path sqliteDbFile() {
        return dataDir().resolve("pokedraft.db");
    }

    public static Path backupsDir() {
        return dataDir().resolve("backups");
    }

    public static Path importsDir() {
        return rootDir().resolve("imports");
    }

    public static Path backupFile(UUID playerUuid) {
        return backupsDir().resolve(playerUuid.toString() + ".dat");
    }

    public static String defaultSqliteUrl() {
        return "jdbc:sqlite:" + sqliteDbFile().toAbsolutePath();
    }

    public static synchronized void ensureDirectoriesAndMigrate() {
        try {
            Files.createDirectories(rootDir());
            Files.createDirectories(loadoutsDir());
            Files.createDirectories(importsDir());
            Files.createDirectories(dataDir());
            Files.createDirectories(backupsDir());
        } catch (IOException e) {
            e.printStackTrace();
        }

        if (initialized) {
            return;
        }
        initialized = true;

        Path serverRoot = Paths.get(".");
        Path configDir = baseConfigDir();
        Path legacyModRoot = configDir.resolve("rtourna");
        Path legacyDataDir = legacyModRoot.resolve("data");

        moveIfMissing(legacyModRoot.resolve("rtourna.yml"), mainConfigFile());
        moveIfMissing(configDir.resolve("rtourna.yml"), mainConfigFile());
        moveIfMissing(serverRoot.resolve("rtourna.yml"), mainConfigFile());
        moveIfMissing(configDir.resolve("pokedraft.yml"), mainConfigFile());
        moveIfMissing(serverRoot.resolve("pokedraft.yml"), mainConfigFile());

        moveIfMissing(legacyModRoot.resolve("gui_theme.json"), guiThemeFile());
        moveIfMissing(configDir.resolve("gui_theme.json"), guiThemeFile());
        moveIfMissing(serverRoot.resolve("gui_theme.json"), guiThemeFile());

        moveIfMissing(legacyModRoot.resolve("tier_presets.json"), tierPresetsFile());
        moveIfMissing(configDir.resolve("tier_presets.json"), tierPresetsFile());
        moveIfMissing(serverRoot.resolve("tier_presets.json"), tierPresetsFile());

        moveIfMissing(legacyDataDir.resolve("rtourna.db"), sqliteDbFile());
        moveIfMissing(legacyModRoot.resolve("rtourna.db"), sqliteDbFile());
        moveIfMissing(legacyModRoot.resolve("database.db"), sqliteDbFile());
        moveIfMissing(configDir.resolve("rtourna.db"), sqliteDbFile());
        moveIfMissing(serverRoot.resolve("rtourna.db"), sqliteDbFile());

        migrateDirectoryContents(legacyModRoot.resolve("loadouts"), loadoutsDir());
        migrateDirectoryContents(configDir.resolve("loadouts"), loadoutsDir());
        migrateDirectoryContents(serverRoot.resolve("loadouts"), loadoutsDir());

        migrateDirectoryContents(legacyDataDir.resolve("backups"), backupsDir());
        migrateDirectoryContents(legacyModRoot.resolve("backups"), backupsDir());
        migrateDirectoryContents(configDir.resolve("backups"), backupsDir());
        migrateDirectoryContents(serverRoot.resolve("backups"), backupsDir());

        deleteDirIfEmpty(legacyDataDir);
        deleteDirIfEmpty(legacyModRoot);
    }

    private static void moveIfMissing(Path source, Path destination) {
        try {
            if (!Files.isRegularFile(source) || Files.exists(destination)) {
                return;
            }
            Path parent = destination.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            if (source.toAbsolutePath().normalize().equals(destination.toAbsolutePath().normalize())) {
                return;
            }
            Files.move(source, destination);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void migrateDirectoryContents(Path sourceDir, Path destinationDir) {
        try {
            if (!Files.isDirectory(sourceDir)) {
                return;
            }
            if (sourceDir.toAbsolutePath().normalize().equals(destinationDir.toAbsolutePath().normalize())) {
                return;
            }
            Files.createDirectories(destinationDir);
            try (Stream<Path> entries = Files.list(sourceDir)) {
                for (Path entry : entries.toList()) {
                    if (Files.isRegularFile(entry)) {
                        moveIfMissing(entry, destinationDir.resolve(entry.getFileName()));
                    }
                }
            }
            deleteDirIfEmpty(sourceDir);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void deleteDirIfEmpty(Path dir) {
        try {
            if (!Files.isDirectory(dir)) {
                return;
            }
            try (Stream<Path> remaining = Files.list(dir)) {
                if (remaining.findAny().isEmpty()) {
                    Files.deleteIfExists(dir);
                }
            }
        } catch (Exception ignored) {
        }
    }
}
