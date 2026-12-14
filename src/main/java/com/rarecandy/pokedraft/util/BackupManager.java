package com.rarecandy.pokedraft.util;

import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.ModPaths;
import com.rarecandy.pokedraft.gui.TournamentManager;
import com.rarecandy.pokedraft.match.BracketManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.io.File;
import java.nio.file.Files;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BackupManager {

    private static final Set<UUID> activeSwappedPlayers = ConcurrentHashMap.newKeySet();
    private static File backupDir;

    public static void init() {
        ModPaths.ensureDirectoriesAndMigrate();
        backupDir = ModPaths.backupsDir().toFile();
        if (!backupDir.exists()) {
            backupDir.mkdirs();
        }
    }

    public static void init(File ignoredFolder) {
        init();
    }

    public static boolean hasActiveBackup(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        return activeSwappedPlayers.contains(uuid) || ModPaths.backupFile(uuid).toFile().exists();
    }

    public static boolean isSwapped(UUID uuid) {
        return uuid != null && activeSwappedPlayers.contains(uuid);
    }

    public static boolean isPlayerSwapped(UUID uuid) {
        return isSwapped(uuid);
    }

    public static void saveBackup(ServerPlayer player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUUID();
        if (backupDir == null) {
            init();
        }
        try {
            Files.createDirectories(ModPaths.backupsDir());
        } catch (Exception ignored) {
        }

        File backupFile = ModPaths.backupFile(uuid).toFile();
        if (activeSwappedPlayers.contains(uuid) || backupFile.exists()) {
            activeSwappedPlayers.add(uuid);
            return;
        }

        try {
            CompoundTag root = new CompoundTag();

            ListTag invBackup = new ListTag();
            player.getInventory().save(invBackup);
            root.put("Inventory", invBackup);

            HolderLookup.Provider provider = ServerLifecycleHooks.getCurrentServer().registryAccess();
            CompoundTag partyBackup = PixelmonCompat.savePartyNbt(player, provider);
            root.put("Party", partyBackup);

            root.putDouble("PosX", player.getX());
            root.putDouble("PosY", player.getY());
            root.putDouble("PosZ", player.getZ());
            root.putString("Dimension", player.level().dimension().location().toString());

            NbtIo.writeCompressed(root, backupFile.toPath());
            activeSwappedPlayers.add(uuid);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static boolean restoreBackup(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        UUID uuid = player.getUUID();
        if (backupDir == null) {
            init();
        }
        File backupFile = ModPaths.backupFile(uuid).toFile();
        if (!backupFile.exists()) {
            activeSwappedPlayers.remove(uuid);
            return false;
        }

        try {
            CompoundTag root = NbtIo.readCompressed(backupFile.toPath(), NbtAccounter.unlimitedHeap());
            HolderLookup.Provider provider = ServerLifecycleHooks.getCurrentServer().registryAccess();

            if (root.contains("Inventory")) {
                player.getInventory().clearContent();
                player.getInventory().load(root.getList("Inventory", 10));
                player.containerMenu.broadcastChanges();
            }

            if (root.contains("Party")) {
                PixelmonCompat.restorePartyNbt(player, root.getCompound("Party"), provider);
            }

            if (root.contains("Dimension")) {
                String rawDim = root.getString("Dimension");
                ResourceLocation dimLoc = ResourceLocation.tryParse(rawDim);
                ServerLevel level = (dimLoc != null && player.server != null)
                        ? player.server.getLevel(ResourceKey.create(Registries.DIMENSION, dimLoc))
                        : null;
                if (level != null) {
                    player.teleportTo(level, root.getDouble("PosX"), root.getDouble("PosY"), root.getDouble("PosZ"), player.getYRot(), player.getXRot());
                } else if (player.server != null) {
                    System.err.println("[PokeDraft] WARNING: Backup return dimension '" + rawDim + "' is not loaded; falling back to overworld spawn.");
                    ServerLevel overworld = player.server.overworld();
                    BlockPos spawn = overworld.getSharedSpawnPos();
                    player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, player.getYRot(), player.getXRot());
                }
            }

            if (!player.hasDisconnected()) {
                backupFile.delete();
                activeSwappedPlayers.remove(uuid);
                if (ConfigManager.sendRestoreMessage) {
                    player.sendSystemMessage(Component.literal("§aYour pre-tournament inventory, party, and location have been safely restored."));
                }
            }

            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    public static void clearBackupOnline(ServerPlayer player) {
        if (player == null || player.hasDisconnected()) {
            return;
        }
        UUID uuid = player.getUUID();
        File backupFile = ModPaths.backupFile(uuid).toFile();
        if (backupFile.exists()) {
            backupFile.delete();
        }
        activeSwappedPlayers.remove(uuid);
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            UUID uuid = player.getUUID();
            if (!TournamentManager.isPlayerInActiveTournament(uuid)) {
                restoreBackup(player);
            } else {
                if (!BracketManager.isInventorySwapped(uuid) && ModPaths.backupFile(uuid).toFile().exists()) {
                    restoreBackup(player);
                }
                TournamentManager.onPlayerReconnect(player);
            }
            TournamentManager.flushPendingRefunds(player);
        }
    }
}
