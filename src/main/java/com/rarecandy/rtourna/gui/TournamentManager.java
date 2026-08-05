package com.rarecandy.rtourna.gui;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.pokemon.stats.BattleStatsType;
import com.pixelmonmod.pixelmon.api.util.helpers.SpriteItemHelper;
import com.rarecandy.rtourna.config.ConfigManager;
import com.rarecandy.rtourna.db.DatabaseManager;
import com.rarecandy.rtourna.match.BracketManager;
import com.rarecandy.rtourna.model.PlayerData;
import com.rarecandy.rtourna.model.PokemonTier;
import com.rarecandy.rtourna.util.BackupManager;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Timer;
import java.util.TimerTask;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class TournamentManager {
    public static final Map<String, Map<UUID, PlayerData>> tierQueues = Map.of(
            "low", new HashMap<>(),
            "medium", new HashMap<>(),
            "high", new HashMap<>()
    );

    public static final Map<UUID, PlayerData> activeTournamentPlayers = new HashMap<>();
    public static final Map<UUID, SimpleContainer> mainContainers = new HashMap<>();
    public static final Map<UUID, SimpleContainer> spinContainers = new HashMap<>();
    public static final Map<UUID, Integer> activeSpinSlots = new HashMap<>();
    public static final Map<UUID, Integer> spinTicksMap = new HashMap<>();

    public static String activeTier = null;
    public static boolean tournamentLocked = false;
    public static boolean countdownActive = false;
    public static int currentPot = 0;

    private static final List<Integer> BUTTON_SLOTS = Arrays.asList(11, 13, 15, 29, 31, 33);
    private static final Map<Integer, List<Integer>> SURROUND_SLOTS = Map.of(
            11, Arrays.asList(2, 10, 12, 20),
            13, Arrays.asList(4, 12, 14, 22),
            15, Arrays.asList(6, 14, 16, 24),
            29, Arrays.asList(20, 28, 30, 38),
            31, Arrays.asList(22, 30, 32, 40),
            33, Arrays.asList(24, 32, 34, 42)
    );

    private static final Random RANDOM = new Random();
    private static final int MAX_SPIN_TICKS = 60;

    public static int getQueueSize(String tier) {
        Map<UUID, PlayerData> q = tierQueues.get(tier.toLowerCase());
        return q != null ? q.size() : 0;
    }

    public static void join(ServerPlayer player, String betTier) {
        String tier = betTier.toLowerCase();
        if (tournamentLocked && activeTier != null) {
            player.sendSystemMessage(Component.literal("§cA tournament (" + activeTier.toUpperCase() + ") is currently running. Please wait."));
            return;
        }

        Map<UUID, PlayerData> queue = tierQueues.get(tier);
        if (queue == null) return;

        if (queue.containsKey(player.getUUID())) {
            player.sendSystemMessage(Component.literal("§cAlready in the " + tier.toUpperCase() + " queue!"));
            return;
        }

        PlayerData data = new PlayerData(player.getUUID(), player.getName().getString(), tier);
        data.setOriginalPos(player.blockPosition());
        data.setOriginalDimension(player.level().dimension().location().toString());

        queue.put(player.getUUID(), data);

        int bet = tier.equals("low") ? ConfigManager.lowBet : (tier.equals("medium") ? ConfigManager.mediumBet : ConfigManager.highBet);
        player.sendSystemMessage(Component.literal("§aJoined " + tier.toUpperCase() + " queue! ($" + bet + ")"));

        int required = ConfigManager.getRequiredPlayers(tier);
        if (queue.size() >= required) {
            startTournamentForTier(player.server.getPlayerList().getPlayers(), tier);
        }
    }

    public static void forceStartRaffle(ServerPlayer admin, String tier) {
        if (tournamentLocked) {
            admin.sendSystemMessage(Component.literal("§cA tournament is already in progress!"));
            return;
        }
        Map<UUID, PlayerData> queue = tierQueues.get(tier.toLowerCase());
        if (queue == null || queue.isEmpty()) {
            admin.sendSystemMessage(Component.literal("§cNo players in " + tier.toUpperCase() + " queue."));
            return;
        }

        startTournamentForTier(admin.server.getPlayerList().getPlayers(), tier.toLowerCase());
        admin.server.getPlayerList().broadcastSystemMessage(Component.literal("§a[Tournament] Admin force-started the " + tier.toUpperCase() + " raffle!"), false);
    }

    private static void startTournamentForTier(List<ServerPlayer> allPlayers, String tier) {
        tournamentLocked = true;
        activeTier = tier;
        Map<UUID, PlayerData> queue = tierQueues.get(tier);

        activeTournamentPlayers.clear();
        activeTournamentPlayers.putAll(queue);

        int bet = tier.equals("low") ? ConfigManager.lowBet : (tier.equals("medium") ? ConfigManager.mediumBet : ConfigManager.highBet);
        currentPot = activeTournamentPlayers.size() * bet;

        queue.clear();

        for (ServerPlayer player : allPlayers) {
            if (activeTournamentPlayers.containsKey(player.getUUID())) {
                openRaffleGUI(player);
            }
        }
    }

    public static void openRaffleGUI(ServerPlayer player) {
        SimpleContainer container = mainContainers.computeIfAbsent(player.getUUID(), u -> new SimpleContainer(54));
        PlayerData data = activeTournamentPlayers.get(player.getUUID());

        for (int i = 0; i < 54; i++) {
            container.setItem(i, new ItemStack(Items.BLACK_STAINED_GLASS_PANE));
        }

        for (int slot : BUTTON_SLOTS) {
            if (data != null && data.getLockedPokemon().containsKey(slot)) {
                container.setItem(slot, SpriteItemHelper.getPhoto(data.getLockedPokemon().get(slot)));

                PokemonTier finalTier = data.getSlotTiers().get(slot);
                List<Integer> surrounds = SURROUND_SLOTS.get(slot);
                if (surrounds != null && finalTier != null) {
                    for (int sSlot : surrounds) {
                        ItemStack rarityPane = new ItemStack(finalTier.getGlassPane());
                        rarityPane.set(DataComponents.CUSTOM_NAME, Component.literal("§l" + finalTier.name()));
                        container.setItem(sSlot, rarityPane);
                    }
                }
            } else {
                ItemStack button = new ItemStack(Items.LIME_STAINED_GLASS_PANE);
                button.set(DataComponents.CUSTOM_NAME, Component.literal("Click to Spin!"));
                container.setItem(slot, button);

                List<Integer> surrounds = SURROUND_SLOTS.get(slot);
                if (surrounds != null) {
                    for (int sSlot : surrounds) {
                        ItemStack borderPane = new ItemStack(Items.GRAY_STAINED_GLASS_PANE);
                        borderPane.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
                        container.setItem(sSlot, borderPane);
                    }
                }
            }
        }

        player.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new RaffleMenu(id, inv, container),
                Component.literal("Raffle Tournament (" + activeTier.toUpperCase() + ")")
        ));
    }

    public static void handleSlotClick(Player player, int slotId) {
        UUID uuid = player.getUUID();
        if (!activeTournamentPlayers.containsKey(uuid) || !BUTTON_SLOTS.contains(slotId)) return;

        PlayerData data = activeTournamentPlayers.get(uuid);
        if (data.getLockedPokemon().containsKey(slotId) || spinTicksMap.containsKey(uuid)) return;

        activeSpinSlots.put(uuid, slotId);
        spinTicksMap.put(uuid, 0);

        PokemonTier randomTier = PokemonTier.values()[RANDOM.nextInt(PokemonTier.values().length)];
        data.getSlotTiers().put(slotId, randomTier);

        if (player instanceof ServerPlayer serverPlayer) {
            open3x9SpinGUI(serverPlayer);
        }
    }

    private static void open3x9SpinGUI(ServerPlayer player) {
        SimpleContainer container = new SimpleContainer(27);
        for (int i = 0; i < 27; i++) {
            container.setItem(i, new ItemStack(Items.GRAY_STAINED_GLASS_PANE));
        }
        spinContainers.put(player.getUUID(), container);

        player.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new RaffleSpinMenu(id, inv, container),
                Component.literal("Spinning Slot...")
        ));
    }

    public static void openTeamPreviewGUI(ServerPlayer player) {
        SimpleContainer container = new SimpleContainer(27);
        PlayerData data = activeTournamentPlayers.get(player.getUUID());
        if (data == null) return;

        for (int i = 0; i < 27; i++) {
            container.setItem(i, new ItemStack(Items.GRAY_STAINED_GLASS_PANE));
        }

        int[] displaySlots = {10, 11, 12, 14, 15, 16};
        int i = 0;

        for (Map.Entry<Integer, Pokemon> entry : data.getLockedPokemon().entrySet()) {
            if (i >= 6) break;
            Pokemon p = entry.getValue();
            ItemStack icon = SpriteItemHelper.getPhoto(p);

            List<Component> lore = new ArrayList<>();
            lore.add(Component.literal("§7Ability: §b" + p.getAbilityName()));
            lore.add(Component.literal("§7Nature: §b" + p.getNature().name()));
            lore.add(Component.literal("§7Held Item: §b" + (p.getHeldItem().isEmpty() ? "None" : p.getHeldItem().getHoverName().getString())));
            lore.add(Component.literal(" "));
            lore.add(Component.literal("§eMoves:"));
            for (com.pixelmonmod.pixelmon.battles.attacks.Attack attack : p.getMoveset()) {
                if (attack != null && attack.getActualMove() != null) {
                    lore.add(Component.literal("§7- §a" + attack.getActualMove().getLocalizedName()));
                }
            }
            lore.add(Component.literal(" "));
            lore.add(Component.literal("§cStats (IV/EV):"));
            lore.add(Component.literal("§7HP: §c" + p.getStat(BattleStatsType.HP) + " §7(" + p.getIVs().getStat(BattleStatsType.HP) + "/" + p.getEVs().getStat(BattleStatsType.HP) + ")"));
            lore.add(Component.literal("§7Atk: §c" + p.getStat(BattleStatsType.ATTACK) + " §7(" + p.getIVs().getStat(BattleStatsType.ATTACK) + "/" + p.getEVs().getStat(BattleStatsType.ATTACK) + ")"));
            lore.add(Component.literal("§7Def: §c" + p.getStat(BattleStatsType.DEFENSE) + " §7(" + p.getIVs().getStat(BattleStatsType.DEFENSE) + "/" + p.getEVs().getStat(BattleStatsType.DEFENSE) + ")"));
            lore.add(Component.literal("§7SpA: §c" + p.getStat(BattleStatsType.SPECIAL_ATTACK) + " §7(" + p.getIVs().getStat(BattleStatsType.SPECIAL_ATTACK) + "/" + p.getEVs().getStat(BattleStatsType.SPECIAL_ATTACK) + ")"));
            lore.add(Component.literal("§7SpD: §c" + p.getStat(BattleStatsType.SPECIAL_DEFENSE) + " §7(" + p.getIVs().getStat(BattleStatsType.SPECIAL_DEFENSE) + "/" + p.getEVs().getStat(BattleStatsType.SPECIAL_DEFENSE) + ")"));
            lore.add(Component.literal("§7Spe: §c" + p.getStat(BattleStatsType.SPEED) + " §7(" + p.getIVs().getStat(BattleStatsType.SPEED) + "/" + p.getEVs().getStat(BattleStatsType.SPEED) + ")"));

            icon.set(DataComponents.LORE, new ItemLore(lore));
            container.setItem(displaySlots[i], icon);
            i++;
        }

        player.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new RaffleSpinMenu(id, inv, container),
                Component.literal("Team Preview")
        ));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        List<UUID> finishedSpins = new ArrayList<>();

        for (Map.Entry<UUID, Integer> entry : spinTicksMap.entrySet()) {
            UUID uuid = entry.getKey();
            int ticks = entry.getValue() + 1;
            spinTicksMap.put(uuid, ticks);

            PlayerData data = activeTournamentPlayers.get(uuid);
            SimpleContainer spinContainer = spinContainers.get(uuid);
            int slot = activeSpinSlots.getOrDefault(uuid, 11);

            if (data == null || spinContainer == null) continue;

            ServerPlayer player = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(uuid);

            if (ticks >= MAX_SPIN_TICKS) {
                finishedSpins.add(uuid);

                PokemonTier finalTier = data.getSlotTiers().get(slot);
                Pokemon generated = finalTier.generate();
                data.getLockedPokemon().put(slot, generated);

                for (int i = 0; i < 9; i++) {
                    ItemStack rarityPaneTop = new ItemStack(finalTier.getGlassPane());
                    rarityPaneTop.set(DataComponents.CUSTOM_NAME, Component.literal("§l" + finalTier.name()));
                    spinContainer.setItem(i, rarityPaneTop);

                    ItemStack rarityPaneBottom = new ItemStack(finalTier.getGlassPane());
                    rarityPaneBottom.set(DataComponents.CUSTOM_NAME, Component.literal("§l" + finalTier.name()));
                    spinContainer.setItem(i + 18, rarityPaneBottom);
                }

                spinContainer.setItem(13, SpriteItemHelper.getPhoto(generated));

                if (player != null) {
                    player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1.0F, 1.0F);
                    CompletableFuture.runAsync(() -> {
                        try {
                            Thread.sleep(1200);
                            player.server.execute(() -> {
                                spinContainers.remove(uuid);
                                openRaffleGUI(player);
                                checkEndTournament(data, player);
                            });
                        } catch (Exception ignored) {
                        }
                    });
                }
            } else {
                if (ticks % 2 == 0) {
                    PokemonTier rollingTier = PokemonTier.values()[RANDOM.nextInt(PokemonTier.values().length)];
                    ItemStack pane = new ItemStack(rollingTier.getGlassPane());
                    pane.set(DataComponents.CUSTOM_NAME, Component.literal("§lRolling: " + rollingTier.name()));

                    for (int i = 0; i < 9; i++) {
                        spinContainer.setItem(i, pane);
                        spinContainer.setItem(i + 18, pane);
                    }

                    for (int i = 9; i < 18; i++) {
                        Pokemon temp = rollingTier.generate();
                        spinContainer.setItem(i, SpriteItemHelper.getPhoto(temp));
                    }

                    SimpleContainer mainCont = mainContainers.get(uuid);
                    if (mainCont != null) {
                        List<Integer> surrounds = SURROUND_SLOTS.get(slot);
                        if (surrounds != null) {
                            for (int sSlot : surrounds) {
                                ItemStack mainPane = new ItemStack(rollingTier.getGlassPane());
                                mainPane.set(DataComponents.CUSTOM_NAME, Component.literal("§l" + rollingTier.name()));
                                mainCont.setItem(sSlot, mainPane);
                            }
                        }
                    }

                    if (player != null) {
                        float pitch = 1.0F + (ticks / (float) MAX_SPIN_TICKS);
                        player.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 0.5F, pitch);
                    }
                }
            }
        }

        for (UUID uuid : finishedSpins) {
            spinTicksMap.remove(uuid);
            activeSpinSlots.remove(uuid);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            UUID uuid = player.getUUID();

            for (Map<UUID, PlayerData> queue : tierQueues.values()) {
                queue.remove(uuid);
            }

            if (activeTournamentPlayers.containsKey(uuid)) {
                PlayerData data = activeTournamentPlayers.get(uuid);
                for (int slot : BUTTON_SLOTS) {
                    if (!data.getLockedPokemon().containsKey(slot)) {
                        PokemonTier tier = data.getSlotTiers().getOrDefault(slot, PokemonTier.COMMON);
                        if (tier == null) tier = PokemonTier.COMMON;
                        data.getLockedPokemon().put(slot, tier.generate());
                    }
                }
                CompletableFuture.runAsync(() -> {
                    DatabaseManager.savePlayerPokemon(uuid, data.getBetTier(), data.getLockedPokemon());
                });

                BracketManager.restorePlayer(player, data);
                BackupManager.restoreBackup(player);
                mainContainers.remove(uuid);
                spinContainers.remove(uuid);
                spinTicksMap.remove(uuid);
                activeSpinSlots.remove(uuid);
            }
        }
    }

    private static void checkEndTournament(PlayerData data, ServerPlayer player) {
        if (data.getLockedPokemon().size() == BUTTON_SLOTS.size()) {
            CompletableFuture.runAsync(() -> {
                DatabaseManager.savePlayerPokemon(data.getPlayerUUID(), data.getBetTier(), data.getLockedPokemon());
            });

            if (player != null) {
                openTeamPreviewGUI(player);
                player.sendSystemMessage(Component.literal("§aYour spins are complete! Review your team in the GUI."));
            }

            boolean allFinished = true;
            for (PlayerData pData : activeTournamentPlayers.values()) {
                if (pData.getLockedPokemon().size() < BUTTON_SLOTS.size()) {
                    allFinished = false;
                    break;
                }
            }

            if (allFinished && tournamentLocked && !countdownActive) {
                countdownActive = true;
                new Timer().schedule(new TimerTask() {
                    int count = 30;

                    @Override
                    public void run() {
                        if (!tournamentLocked) {
                            this.cancel();
                            return;
                        }

                        if (count == 30) {
                            BracketManager.broadcastTitle("§aAll Spins Complete!", "Review your team! Matches begin in 30s.");
                        } else if (count == 10) {
                            BracketManager.broadcastTitle("§c10 Seconds!", "Prepare for battle!");
                        } else if (count == 5) {
                            BracketManager.broadcastTitle("§c5 Seconds!", "Matchmaking...");
                        } else if (count == 0) {
                            net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer().execute(() -> {
                                BracketManager.startBracket(activeTournamentPlayers.values().stream().toList());
                            });
                            this.cancel();
                        }
                        count--;
                    }
                }, 0, 1000);
            }
        }
    }

    public static void hardReset() {
        for (Map<UUID, PlayerData> queue : tierQueues.values()) {
            queue.clear();
        }
        BracketManager.clearActiveBattles();
        activeTournamentPlayers.clear();
        mainContainers.clear();
        spinContainers.clear();
        spinTicksMap.clear();
        activeSpinSlots.clear();
        tournamentLocked = false;
        countdownActive = false;
        activeTier = null;
        currentPot = 0;
    }
}