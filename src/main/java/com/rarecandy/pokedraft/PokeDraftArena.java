package com.rarecandy.pokedraft;

import com.rarecandy.pokedraft.command.TournamentCommand;
import com.rarecandy.pokedraft.compat.EconomyBridge;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.ModPaths;
import com.rarecandy.pokedraft.db.DatabaseManager;
import com.rarecandy.pokedraft.gui.StudioChatInputManager;
import com.rarecandy.pokedraft.gui.TournamentManager;
import com.rarecandy.pokedraft.integration.PAPIExpansion;
import com.rarecandy.pokedraft.match.BracketManager;
import com.rarecandy.pokedraft.match.TournamentScheduler;
import com.rarecandy.pokedraft.util.BackupManager;
import com.rarecandy.pokedraft.util.PermissionHelper;
import com.rarecandy.pokedraft.util.ServerTaskScheduler;
import com.rarecandy.pokedraft.util.TournamentGuardListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

@Mod(PokeDraftArena.MOD_ID)
public class PokeDraftArena {

    public static final String MOD_ID = "pokedraft";

    public PokeDraftArena(IEventBus modEventBus) {
        modEventBus.addListener(this::setup);
        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.register(TournamentManager.class);
        NeoForge.EVENT_BUS.register(BracketManager.class);
        NeoForge.EVENT_BUS.register(BackupManager.class);
        NeoForge.EVENT_BUS.register(ServerTaskScheduler.class);
        NeoForge.EVENT_BUS.register(TournamentGuardListener.class);
        NeoForge.EVENT_BUS.register(StudioChatInputManager.class);
        NeoForge.EVENT_BUS.register(PermissionHelper.class);
    }

    private void setup(final FMLCommonSetupEvent event) {
        ModPaths.ensureDirectoriesAndMigrate();

        ConfigManager.loadConfig();
        DatabaseManager.init();
        BackupManager.init();
        TournamentGuardListener.registerPixelmonGuards();

        try {
            Class.forName("me.clip.placeholderapi.expansion.PlaceholderExpansion");
            new PAPIExpansion().register();
        } catch (Throwable ignored) {
        }
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        TournamentCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        EconomyBridge.init();
        TournamentScheduler.start();
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        TournamentScheduler.stop();
        TournamentManager.onServerStopping(event.getServer());
        StudioChatInputManager.clearAll();
        ServerTaskScheduler.clearAll();
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        DatabaseManager.shutdown();
    }
}
