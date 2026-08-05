package com.rarecandy.rtourna.match;

import com.pixelmonmod.pixelmon.Pixelmon;
import com.pixelmonmod.pixelmon.api.battles.BattleResults;
import com.pixelmonmod.pixelmon.api.economy.BankAccountProxy;
import com.pixelmonmod.pixelmon.api.events.battles.BattleEndEvent;
import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.storage.PlayerPartyStorage;
import com.pixelmonmod.pixelmon.api.storage.StorageProxy;
import com.pixelmonmod.pixelmon.battles.api.BattleBuilder;
import com.pixelmonmod.pixelmon.battles.controller.participants.BattleParticipant;
import com.pixelmonmod.pixelmon.battles.controller.participants.PlayerParticipant;
import com.rarecandy.rtourna.config.ConfigManager;
import com.rarecandy.rtourna.gui.TournamentManager;
import com.rarecandy.rtourna.model.Arena;
import com.rarecandy.rtourna.model.PlayerData;
import com.rarecandy.rtourna.util.BackupManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;
import java.util.UUID;

public class BracketManager {

    private static List<PlayerData> remainingPlayers = new ArrayList<>();
    private static final Map<Integer, PlayerData[]> activeMatches = new HashMap<>();
    private static final List<UUID> activeBattleUUIDs = new ArrayList<>();
    private static int currentRoundSize = 0;
    private static boolean isRegistered = false;

    public static void startBracket(List<PlayerData> players) {
        if (!isRegistered) {
            Pixelmon.EVENT_BUS.register(BracketManager.class);
            isRegistered = true;
        }
        remainingPlayers = new ArrayList<>(players);
        processRound();
    }

    private static void processRound() {
        currentRoundSize = remainingPlayers.size();

        if (remainingPlayers.size() <= 1) {
            if (remainingPlayers.size() == 1) {
                PlayerData winner = remainingPlayers.get(0);
                ServerPlayer player = ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(winner.getPlayerUUID());
                if (player != null) {
                    broadcastTitle("Tournament Over!", player.getName().getString() + " has won the tournament!");
                    issuePrize(player, 1);
                    issueItemRewards(player, winner.getBetTier());
                    restorePlayer(player, winner);
                    BackupManager.restoreBackup(player);
                }
                TournamentManager.activeTournamentPlayers.remove(winner.getPlayerUUID());
            }
            TournamentManager.hardReset();
            return;
        }

        broadcastTitle("Next Round!", "Brackets have been generated.");

        for (int i = 0; i < remainingPlayers.size(); i += 2) {
            if (i + 1 < remainingPlayers.size()) {
                PlayerData p1 = remainingPlayers.get(i);
                PlayerData p2 = remainingPlayers.get(i + 1);
                setupMatch(p1, p2);
            } else {
                ServerPlayer player = ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(remainingPlayers.get(i).getPlayerUUID());
                if (player != null) {
                    sendTitle(player, "Bye Week!", "You automatically advance.", "green");
                }
            }
        }
    }

    private static void setupMatch(PlayerData data1, PlayerData data2) {
        ServerPlayer p1 = ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(data1.getPlayerUUID());
        ServerPlayer p2 = ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(data2.getPlayerUUID());

        int matchId = data1.getPlayerUUID().hashCode() + data2.getPlayerUUID().hashCode();
        activeMatches.put(matchId, new PlayerData[]{data1, data2});

        if (p1 == null || p2 == null) {
            ServerLifecycleHooks.getCurrentServer().getPlayerList().broadcastSystemMessage(Component.literal("§c[Tournament] Waiting for offline players to reconnect before starting match..."), false);
            return;
        }

        sendTitle(p1, "Match Starting!", "VS " + p2.getName().getString(), "red");
        sendTitle(p2, "Match Starting!", "VS " + p1.getName().getString(), "red");

        Arena arena = getFreeArena();
        if (arena == null) {
            p1.sendSystemMessage(Component.literal("§cNo arenas available, please wait..."));
            p2.sendSystemMessage(Component.literal("§cNo arenas available, please wait..."));
            return;
        }

        arena.setInUse(true);

        ServerLevel level = p1.server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.tryParse(arena.getDimension())));
        if (level != null) {
            p1.teleportTo(level, arena.getP1x(), arena.getP1y(), arena.getP1z(), 0, 0);
            p2.teleportTo(level, arena.getP2x(), arena.getP2y(), arena.getP2z(), 0, 0);
        }

        new Timer().schedule(new TimerTask() {
            int count = 5;

            @Override
            public void run() {
                if (count > 0) {
                    String color = count > 3 ? "red" : (count > 1 ? "yellow" : "green");
                    sendTitle(p1, String.valueOf(count), "Battle in " + count, color);
                    sendTitle(p2, String.valueOf(count), "Battle in " + count, color);
                    count--;
                } else {
                    activeBattleUUIDs.add(p1.getUUID());
                    activeBattleUUIDs.add(p2.getUUID());
                    p1.server.execute(() -> {
                        if (p1.isAlive() && !p1.hasDisconnected() && p2.isAlive() && !p2.hasDisconnected()) {
                            swapToTournamentParty(p1, data1);
                            swapToTournamentParty(p2, data2);
                            PlayerParticipant part1 = new PlayerParticipant(p1);
                            PlayerParticipant part2 = new PlayerParticipant(p2);
                            BattleBuilder.builder()
                                    .teamOne(part1)
                                    .teamTwo(part2)
                                    .registryAccess(p1.server.registryAccess())
                                    .start();
                        }
                    });
                    this.cancel();
                }
            }
        }, 0, 1000);
    }

    private static Arena getFreeArena() {
        for (Arena arena : ConfigManager.arenas) {
            if (!arena.isInUse()) return arena;
        }
        return null;
    }

    public static void swapToTournamentParty(ServerPlayer player, PlayerData data) {
        if (data.getOriginalParty() == null) {
            PlayerPartyStorage party = StorageProxy.getPartyNow(player);
            CompoundTag backup = new CompoundTag();
            HolderLookup.Provider provider = ServerLifecycleHooks.getCurrentServer().registryAccess();
            party.writeToNBT(backup, provider);
            data.setOriginalParty(backup);

            ListTag invBackup = new ListTag();
            player.getInventory().save(invBackup);
            data.setOriginalInventory(invBackup);
        }

        BackupManager.saveBackup(player);

        PlayerPartyStorage party = StorageProxy.getPartyNow(player);
        for (int i = 0; i < 6; i++) {
            data.getOriginalPartyMemory()[i] = party.get(i);
            party.set(i, null);
        }

        int slot = 0;
        for (Map.Entry<Integer, Pokemon> entry : data.getLockedPokemon().entrySet()) {
            if (slot < 6) {
                Pokemon p = entry.getValue();
                p.setLevel(100);
                p.heal();
                party.set(slot, p);
                slot++;
            }
        }
        player.getInventory().clearContent();
    }

    public static void restorePlayer(ServerPlayer player, PlayerData data) {
        if (player == null || data == null) return;

        PlayerPartyStorage party = StorageProxy.getPartyNow(player);
        for (int i = 0; i < 6; i++) {
            if (data.getOriginalPartyMemory()[i] != null) {
                party.set(i, data.getOriginalPartyMemory()[i]);
            }
        }

        if (data.getOriginalInventory() != null) {
            player.getInventory().clearContent();
            player.getInventory().load(data.getOriginalInventory());
        }

        if (data.getOriginalPos() != null && data.getOriginalDimension() != null) {
            ServerLevel level = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.tryParse(data.getOriginalDimension())));
            if (level != null) {
                BlockPos pos = data.getOriginalPos();
                player.teleportTo(level, pos.getX(), pos.getY(), pos.getZ(), 0, 0);
            }
        }
    }

    private static void issuePrize(ServerPlayer player, int placement) {
        double percentage = placement == 1 ? ConfigManager.firstPlaceCut : (placement == 2 ? ConfigManager.secondPlaceCut : ConfigManager.thirdPlaceCut);
        int amount = (int) (TournamentManager.currentPot * (percentage / 100.0));

        if (placement == 3 && currentRoundSize == 4) {
            amount /= 2;
        }

        if (amount > 0) {
            final int finalAmount = amount;
            BankAccountProxy.getBankAccount(player).thenAccept(account -> {
                player.server.execute(() -> {
                    if (account != null) {
                        account.add(BigDecimal.valueOf(finalAmount));
                        String suffix = placement == 1 ? "st" : (placement == 2 ? "nd" : "rd");
                        player.sendSystemMessage(Component.literal("§aYou received §e$" + finalAmount + " §afor placing §e" + placement + suffix + "§a!"));
                    }
                });
            });
        }
    }

    private static void issueItemRewards(ServerPlayer player, String tier) {
        List<String> commands = ConfigManager.rewards.get(tier);
        if (commands != null) {
            for (String cmd : commands) {
                String parsed = cmd.replace("%player%", player.getName().getString());
                player.server.getCommands().performPrefixedCommand(player.server.createCommandSourceStack(), parsed);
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
        if (player == null || player.server == null) return;
        String target = player.getName().getString();

        player.server.getCommands().performPrefixedCommand(player.server.createCommandSourceStack(), "title " + target + " subtitle {\"text\":\"" + subtitle + "\",\"color\":\"white\"}");
        player.server.getCommands().performPrefixedCommand(player.server.createCommandSourceStack(), "title " + target + " title {\"text\":\"" + title + "\",\"color\":\"" + color + "\",\"bold\":true}");
    }

    public static boolean adminKick(String targetName) {
        Integer matchKey = null;
        PlayerData winnerData = null;
        PlayerData loserData = null;
        UUID targetUUID = null;

        for (PlayerData p : TournamentManager.activeTournamentPlayers.values()) {
            if (p.getPlayerName().equalsIgnoreCase(targetName)) {
                targetUUID = p.getPlayerUUID();
                break;
            }
        }
        if (targetUUID == null) return false;

        final UUID fTargetUUID = targetUUID;
        remainingPlayers.removeIf(p -> p.getPlayerUUID().equals(fTargetUUID));

        for (Map.Entry<Integer, PlayerData[]> entry : activeMatches.entrySet()) {
            PlayerData[] pData = entry.getValue();
            if (pData[0].getPlayerUUID().equals(targetUUID) || pData[1].getPlayerUUID().equals(targetUUID)) {
                matchKey = entry.getKey();
                if (pData[0].getPlayerUUID().equals(targetUUID)) {
                    loserData = pData[0];
                    winnerData = pData[1];
                } else {
                    loserData = pData[1];
                    winnerData = pData[0];
                }
                break;
            }
        }

        if (loserData != null) {
            TournamentManager.activeTournamentPlayers.remove(targetUUID);
            activeBattleUUIDs.remove(targetUUID);
            if (winnerData != null) activeBattleUUIDs.remove(winnerData.getPlayerUUID());

            ServerPlayer loserPlayer = ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(targetUUID);
            if (loserPlayer != null) {
                restorePlayer(loserPlayer, loserData);
                BackupManager.restoreBackup(loserPlayer);
            }

            if (matchKey != null) {
                activeMatches.remove(matchKey);
                ServerLifecycleHooks.getCurrentServer().getPlayerList().broadcastSystemMessage(Component.literal("§a[Tournament] §e" + targetName + " §awas kicked. The opponent advances!"), false);

                ServerPlayer winnerPlayer = ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(winnerData.getPlayerUUID());
                freeArenaNear(winnerPlayer, loserPlayer);

                if (activeMatches.isEmpty()) {
                    processRound();
                }
            }
        } else {
            TournamentManager.activeTournamentPlayers.remove(targetUUID);
            activeBattleUUIDs.remove(targetUUID);
        }
        return true;
    }

    public static void clearActiveBattles() {
        activeBattleUUIDs.clear();
        activeMatches.clear();
        remainingPlayers.clear();
    }

    @SubscribeEvent
    public static void onBattleEnd(BattleEndEvent event) {
        boolean isTournament = false;
        for (BattleParticipant part : event.getResults().keySet()) {
            if (part.getEntity() instanceof ServerPlayer p) {
                if (activeBattleUUIDs.contains(p.getUUID())) {
                    isTournament = true;
                    break;
                }
            }
        }

        if (!isTournament) return;

        for (Map.Entry<Integer, PlayerData[]> entry : activeMatches.entrySet()) {
            PlayerData[] pData = entry.getValue();
            boolean matchFound = false;

            PlayerData winnerData = null;
            PlayerData loserData = null;
            ServerPlayer winnerPlayer = null;
            ServerPlayer loserPlayer = null;

            for (BattleParticipant part : event.getResults().keySet()) {
                if (part.getEntity() instanceof ServerPlayer p) {
                    if (p.getUUID().equals(pData[0].getPlayerUUID()) || p.getUUID().equals(pData[1].getPlayerUUID())) {
                        matchFound = true;
                        if (event.getResults().get(part) == BattleResults.VICTORY) {
                            winnerPlayer = p;
                            winnerData = p.getUUID().equals(pData[0].getPlayerUUID()) ? pData[0] : pData[1];
                        } else if (event.getResults().get(part) == BattleResults.DEFEAT) {
                            loserPlayer = p;
                            loserData = p.getUUID().equals(pData[0].getPlayerUUID()) ? pData[0] : pData[1];
                        }
                    }
                }
            }

            if (matchFound) {
                if (winnerPlayer != null) activeBattleUUIDs.remove(winnerPlayer.getUUID());
                if (loserPlayer != null) activeBattleUUIDs.remove(loserPlayer.getUUID());

                if (winnerData != null && loserData != null) {
                    if (loserPlayer != null) {
                        if (currentRoundSize == 2) {
                            issuePrize(loserPlayer, 2);
                        } else if (currentRoundSize <= 4 && currentRoundSize > 2) {
                            issuePrize(loserPlayer, 3);
                        }
                        restorePlayer(loserPlayer, loserData);
                        BackupManager.restoreBackup(loserPlayer);
                    }

                    remainingPlayers.remove(loserData);
                    TournamentManager.activeTournamentPlayers.remove(loserData.getPlayerUUID());

                    freeArenaNear(winnerPlayer, loserPlayer);
                    activeMatches.remove(entry.getKey());

                    if (activeMatches.isEmpty()) {
                        processRound();
                    }
                } else {
                    ServerLifecycleHooks.getCurrentServer().getPlayerList().broadcastSystemMessage(Component.literal("§c[Tournament] Match ended abnormally (Disconnect/Flee). Forcing restart..."), false);
                    setupMatch(pData[0], pData[1]);
                }
                break;
            }
        }
    }

    private static void freeArenaNear(ServerPlayer p1, ServerPlayer p2) {
        for (Arena arena : ConfigManager.arenas) {
            if (p1 != null && p1.level().dimension().location().toString().equals(arena.getDimension())) {
                if (p1.distanceToSqr(arena.getP1x(), arena.getP1y(), arena.getP1z()) < 2500) {
                    arena.setInUse(false);
                    return;
                }
            }
        }
    }
}