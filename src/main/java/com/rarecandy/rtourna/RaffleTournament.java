package com.rarecandy.rtourna;

import com.rarecandy.rtourna.command.TournamentCommand;
import com.rarecandy.rtourna.config.ConfigManager;
import com.rarecandy.rtourna.db.DatabaseManager;
import com.rarecandy.rtourna.gui.TournamentManager;
import com.rarecandy.rtourna.integration.PAPIExpansion;
import com.rarecandy.rtourna.match.BracketManager;
import com.rarecandy.rtourna.util.BackupManager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

import java.io.File;

@Mod("rtourna")
public class RaffleTournament {

    public RaffleTournament(IEventBus modEventBus) {
        modEventBus.addListener(this::setup);
        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.register(TournamentManager.class);
        NeoForge.EVENT_BUS.register(BracketManager.class);
        NeoForge.EVENT_BUS.register(BackupManager.class);
    }

    private void setup(final FMLCommonSetupEvent event) {
        File modFolder = new File(FMLPaths.CONFIGDIR.get().toFile(), "rtourna");
        if (!modFolder.exists()) {
            modFolder.mkdirs();
        }

        ConfigManager.loadConfig(modFolder);
        DatabaseManager.init(modFolder);
        BackupManager.init(modFolder);

        try {
            Class.forName("me.clip.placeholderapi.expansion.PlaceholderExpansion");
            new PAPIExpansion().register();
        } catch (ClassNotFoundException ignored) {
        }
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        TournamentCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        DatabaseManager.close();
    }
}