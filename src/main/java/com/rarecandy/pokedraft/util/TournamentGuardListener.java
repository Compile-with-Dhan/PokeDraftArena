package com.rarecandy.pokedraft.util;

import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import com.rarecandy.pokedraft.gui.TournamentManager;
import com.rarecandy.pokedraft.match.BracketManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Locale;
import java.util.UUID;

public class TournamentGuardListener {

    private static boolean pixelmonGuardsRegistered = false;
    private static int arenaSafetyTickCounter = 0;

    public static void registerPixelmonGuards() {
        if (!pixelmonGuardsRegistered) {
            PixelmonCompat.registerTournamentGuards(
                    TournamentManager::isPlayerInActiveTournament,
                    BracketManager::isInBattle,
                    BackupManager::isPlayerSwapped
            );
            pixelmonGuardsRegistered = true;
        }
    }

    private static boolean isSwappedOrTempParty(UUID uuid) {
        return BackupManager.isPlayerSwapped(uuid) || BracketManager.isInventorySwapped(uuid);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!TournamentManager.isPlayerInActiveTournament(player.getUUID())) {
            return;
        }
        if (TournamentManager.isDraftOpenerItem(event.getItemStack())) {
            event.setCanceled(true);
            TournamentManager.openActiveDraftMenu(player);
        }
    }

    @SubscribeEvent
    public static void onItemToss(ItemTossEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player
                && (TournamentManager.isPlayerInActiveTournament(player.getUUID()) || isSwappedOrTempParty(player.getUUID()))) {
            event.setCanceled(true);
            ItemStack stack = event.getEntity().getItem();
            if (TournamentManager.isDraftOpenerItem(stack)) {
                TournamentManager.giveDraftConsoleItem(player);
                return;
            }
            if (!stack.isEmpty()) {
                player.getInventory().add(stack.copy());
            }
            player.sendSystemMessage(Component.literal("§cYou cannot drop items during an active tournament."));
        }
    }

    @SubscribeEvent
    public static void onCommand(CommandEvent event) {
        if (!(event.getParseResults().getContext().getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!TournamentManager.isPlayerInActiveTournament(player.getUUID())) {
            return;
        }

        String raw = event.getParseResults().getReader().getString().trim();
        if (raw.startsWith("/")) {
            raw = raw.substring(1);
        }
        if (raw.isEmpty()) {
            return;
        }

        int spaceIndex = raw.indexOf(' ');
        String root = (spaceIndex >= 0 ? raw.substring(0, spaceIndex) : raw).toLowerCase(Locale.ROOT);
        int colonIndex = root.indexOf(':');
        if (colonIndex >= 0 && colonIndex + 1 < root.length()) {
            root = root.substring(colonIndex + 1);
        }

        if (root.equals("pokedraft") || root.equals("draft") || root.equals("pd")) {
            return;
        }

        for (String blocked : ConfigManager.blockedCommands) {
            if (blocked != null && blocked.trim().equalsIgnoreCase(root)) {
                event.setCanceled(true);
                player.sendSystemMessage(Component.literal("§cCommand /" + root + " is disabled during an active tournament."));
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        UUID uuid = player.getUUID();
        boolean inTournament = TournamentManager.isPlayerInActiveTournament(uuid);
        boolean swapped = isSwappedOrTempParty(uuid);
        if (!inTournament && !swapped) {
            return;
        }

        if (inTournament && TournamentManager.isDraftOpenerItem(event.getItemStack())) {
            event.setCanceled(true);
            TournamentManager.openActiveDraftMenu(player);
            return;
        }

        Block block = event.getLevel().getBlockState(event.getPos()).getBlock();
        if (swapped && PixelmonCompat.isBlockedStorageOrDisplayBlock(block)) {
            event.setCanceled(true);
            player.sendSystemMessage(Component.literal("§cStorage, machines, and display blocks are disabled while your temporary tournament team is active."));
            return;
        }

        if (inTournament && PixelmonCompat.isBlockedMachineBlock(block)) {
            event.setCanceled(true);
            player.sendSystemMessage(Component.literal("§cPCs, Healers, Cloning Machines, and Trade Machines are disabled during an active tournament."));
            return;
        }

        if (swapped) {
            BlockEntity be = event.getLevel().getBlockEntity(event.getPos());
            if (be instanceof Container || be instanceof MenuProvider) {
                event.setCanceled(true);
                player.sendSystemMessage(Component.literal("§cContainers are disabled while your tournament team is active."));
            }
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        handleEntityInteract(event, event.getTarget());
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        handleEntityInteract(event, event.getTarget());
    }

    private static void handleEntityInteract(PlayerInteractEvent event, Entity target) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isSwappedOrTempParty(player.getUUID())) {
            return;
        }
        if (target instanceof ItemFrame || target instanceof ArmorStand) {
            if (event instanceof ICancellableEvent cancellable) {
                cancellable.setCanceled(true);
            }
            player.sendSystemMessage(Component.literal("§cDisplay entities are locked while your temporary tournament team is active."));
        }
    }

    @SubscribeEvent
    public static void onContainerOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!isSwappedOrTempParty(player.getUUID())) {
            return;
        }

        AbstractContainerMenu menu = event.getContainer();
        if (!(menu instanceof SafeContainerMenu) && menu != player.inventoryMenu) {
            ServerTaskScheduler.scheduleDelayed(0, () -> {
                if (player.containerMenu == menu) {
                    player.closeContainer();
                }
            });
            player.sendSystemMessage(Component.literal("§cExternal containers are disabled while your tournament team is active."));
        }
    }

    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer target
                && (BracketManager.isInArenaProtection(target.getUUID()) || BracketManager.isSpectating(target.getUUID()))) {
            event.setCanceled(true);
            target.clearFire();
            return;
        }
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof ServerPlayer sp
                && (BracketManager.isInArenaProtection(sp.getUUID()) || BracketManager.isSpectating(sp.getUUID()))) {
            event.setCanceled(true);
            return;
        }
        Entity directAttacker = event.getSource().getDirectEntity();
        if (directAttacker instanceof ServerPlayer sp
                && (BracketManager.isInArenaProtection(sp.getUUID()) || BracketManager.isSpectating(sp.getUUID()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        arenaSafetyTickCounter++;
        if (arenaSafetyTickCounter % 20 != 0) {
            return;
        }
        for (ServerPlayer sp : event.getServer().getPlayerList().getPlayers()) {
            if (BracketManager.isInArenaProtection(sp.getUUID()) || BracketManager.isSpectating(sp.getUUID())) {
                sp.clearFire();
                if (sp.getFoodData().getFoodLevel() < 20) {
                    sp.getFoodData().setFoodLevel(20);
                }
                if (sp.getFoodData().getSaturationLevel() < 5.0F) {
                    sp.getFoodData().setSaturation(5.0F);
                }
                sp.getFoodData().setExhaustion(0.0F);
            }
        }
    }
}
