package com.rarecandy.rtourna.util;

import com.pixelmonmod.pixelmon.api.storage.PlayerPartyStorage;
import com.pixelmonmod.pixelmon.api.storage.StorageProxy;
import com.rarecandy.rtourna.config.ConfigManager;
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

public class BackupManager {

    private static File backupDir;

    public static void init(File modFolder) {
        backupDir = new File(modFolder, "backups");
        if (!backupDir.exists()) {
            backupDir.mkdirs();
        }
    }

    public static void saveBackup(ServerPlayer player) {
        if (backupDir == null) return;
        if (!backupDir.exists()) backupDir.mkdirs();

        File backupFile = new File(backupDir, player.getUUID().toString() + ".dat");
        try {
            CompoundTag root = new CompoundTag();

            ListTag invBackup = new ListTag();
            player.getInventory().save(invBackup);
            root.put("Inventory", invBackup);

            CompoundTag partyBackup = new CompoundTag();
            HolderLookup.Provider provider = ServerLifecycleHooks.getCurrentServer().registryAccess();
            StorageProxy.getPartyNow(player).writeToNBT(partyBackup, provider);
            root.put("Party", partyBackup);

            root.putDouble("PosX", player.getX());
            root.putDouble("PosY", player.getY());
            root.putDouble("PosZ", player.getZ());
            root.putString("Dimension", player.level().dimension().location().toString());

            NbtIo.writeCompressed(root, backupFile.toPath());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static boolean restoreBackup(ServerPlayer player) {
        if (backupDir == null) return false;
        File backupFile = new File(backupDir, player.getUUID().toString() + ".dat");
        if (!backupFile.exists()) return false;

        try {
            CompoundTag root = NbtIo.readCompressed(backupFile.toPath(), NbtAccounter.unlimitedHeap());
            HolderLookup.Provider provider = ServerLifecycleHooks.getCurrentServer().registryAccess();

            if (root.contains("Inventory")) {
                player.getInventory().clearContent();
                player.getInventory().load(root.getList("Inventory", 10));
            }

            if (root.contains("Party")) {
                PlayerPartyStorage party = StorageProxy.getPartyNow(player);
                party.readFromNBT(root.getCompound("Party"), provider);
            }

            if (root.contains("Dimension")) {
                ServerLevel level = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.tryParse(root.getString("Dimension"))));
                if (level != null) {
                    player.teleportTo(level, root.getDouble("PosX"), root.getDouble("PosY"), root.getDouble("PosZ"), player.getYRot(), player.getXRot());
                }
            }

            backupFile.delete();

            if (ConfigManager.sendRestoreMessage) {
                player.sendSystemMessage(Component.literal("§aYour pre-tournament inventory and location have been safely restored."));
            }

            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            restoreBackup(player);
        }
    }
}