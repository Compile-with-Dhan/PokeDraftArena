package com.rarecandy.rtourna.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.rarecandy.rtourna.config.ConfigManager;
import com.rarecandy.rtourna.gui.MainMenu;
import com.rarecandy.rtourna.gui.TournamentManager;
import com.rarecandy.rtourna.match.BracketManager;
import com.rarecandy.rtourna.model.Arena;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class TournamentCommand {

    private static final SuggestionProvider<CommandSourceStack> TIER_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("low", "medium", "high"), builder);

    private static final SuggestionProvider<CommandSourceStack> POINT_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("p1", "p2"), builder);

    private static final SuggestionProvider<CommandSourceStack> ARENA_SUGGESTIONS = (context, builder) -> {
        List<String> names = new ArrayList<>();
        for (Arena a : ConfigManager.arenas) {
            names.add(a.getName());
        }
        return SharedSuggestionProvider.suggest(names, builder);
    };

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rtourna")
                .executes(context -> {
                    CommandSourceStack source = context.getSource();
                    if (source.getEntity() instanceof ServerPlayer player) {
                        MainMenu.open(player);
                    } else {
                        source.sendSuccess(() -> Component.literal("§cThis command must be executed by a player."), false);
                    }
                    return 1;
                })
                .then(Commands.literal("start")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            executeStart(context.getSource(), "low");
                            return 1;
                        })
                        .then(Commands.argument("tier", StringArgumentType.string())
                                .suggests(TIER_SUGGESTIONS)
                                .executes(context -> {
                                    String tier = StringArgumentType.getString(context, "tier");
                                    executeStart(context.getSource(), tier);
                                    return 1;
                                })
                        )
                )
                .then(Commands.literal("listarenas")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            source.sendSuccess(() -> Component.literal("§6--- Registered Arenas ---"), false);
                            for (Arena a : ConfigManager.arenas) {
                                source.sendSuccess(() -> Component.literal("§e" + a.getName() + " §7- In Use: " + (a.isInUse() ? "§cYes" : "§aNo")), false);
                            }
                            return 1;
                        })
                )
                .then(Commands.literal("reload")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            File modFolder = new File(FMLPaths.CONFIGDIR.get().toFile(), "rtourna");
                            ConfigManager.loadConfig(modFolder);
                            context.getSource().sendSuccess(() -> Component.literal("§a[RaffleTournament] Configuration reloaded successfully!"), true);
                            return 1;
                        })
                )
                .then(Commands.literal("deletearena")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .suggests(ARENA_SUGGESTIONS)
                                .executes(context -> {
                                    String name = StringArgumentType.getString(context, "name");
                                    boolean removed = ConfigManager.arenas.removeIf(a -> a.getName().equalsIgnoreCase(name));

                                    if (removed) {
                                        File modFolder = new File(FMLPaths.CONFIGDIR.get().toFile(), "rtourna");
                                        ConfigManager.saveConfig(modFolder);
                                        context.getSource().sendSuccess(() -> Component.literal("§aSuccessfully deleted arena: " + name), true);
                                    } else {
                                        context.getSource().sendFailure(Component.literal("§cArena not found: " + name));
                                    }
                                    return 1;
                                })
                        )
                )
                .then(Commands.literal("setarena")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("point", StringArgumentType.string())
                                .suggests(POINT_SUGGESTIONS)
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .suggests(ARENA_SUGGESTIONS)
                                        .executes(context -> {
                                            CommandSourceStack source = context.getSource();
                                            if (source.getEntity() instanceof ServerPlayer player) {
                                                String point = StringArgumentType.getString(context, "point").toLowerCase();
                                                String name = StringArgumentType.getString(context, "name");

                                                if (!point.equals("p1") && !point.equals("p2")) {
                                                    source.sendFailure(Component.literal("§cPoint must be either 'p1' or 'p2'."));
                                                    return 0;
                                                }

                                                double x = player.getX();
                                                double y = player.getY();
                                                double z = player.getZ();
                                                String dimension = player.level().dimension().location().toString();

                                                Arena existing = null;
                                                for (Arena a : ConfigManager.arenas) {
                                                    if (a.getName().equalsIgnoreCase(name)) {
                                                        existing = a;
                                                        break;
                                                    }
                                                }

                                                if (existing != null) {
                                                    ConfigManager.arenas.remove(existing);
                                                    double p1x = point.equals("p1") ? x : existing.getP1x();
                                                    double p1y = point.equals("p1") ? y : existing.getP1y();
                                                    double p1z = point.equals("p1") ? z : existing.getP1z();
                                                    double p2x = point.equals("p2") ? x : existing.getP2x();
                                                    double p2y = point.equals("p2") ? y : existing.getP2y();
                                                    double p2z = point.equals("p2") ? z : existing.getP2z();
                                                    String dim = point.equals("p1") ? dimension : existing.getDimension();

                                                    ConfigManager.arenas.add(new Arena(name, dim, p1x, p1y, p1z, p2x, p2y, p2z));
                                                } else {
                                                    double p1x = point.equals("p1") ? x : 0;
                                                    double p1y = point.equals("p1") ? y : 0;
                                                    double p1z = point.equals("p1") ? z : 0;
                                                    double p2x = point.equals("p2") ? x : 0;
                                                    double p2y = point.equals("p2") ? y : 0;
                                                    double p2z = point.equals("p2") ? z : 0;

                                                    ConfigManager.arenas.add(new Arena(name, dimension, p1x, p1y, p1z, p2x, p2y, p2z));
                                                }

                                                File modFolder = new File(FMLPaths.CONFIGDIR.get().toFile(), "rtourna");
                                                ConfigManager.saveConfig(modFolder);
                                                source.sendSuccess(() -> Component.literal("§aSet " + point.toUpperCase() + " for arena '" + name + "' at your location!"), true);
                                            } else {
                                                source.sendFailure(Component.literal("§cSetting an arena position requires a player location."));
                                            }
                                            return 1;
                                        })
                                )
                        )
                )
                .then(Commands.literal("kick")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("playerName", StringArgumentType.string())
                                .executes(context -> {
                                    String targetName = StringArgumentType.getString(context, "playerName");
                                    boolean success = BracketManager.adminKick(targetName);
                                    if (success) {
                                        context.getSource().sendSuccess(() -> Component.literal("Kicked " + targetName + " from the tournament."), true);
                                    } else {
                                        context.getSource().sendFailure(Component.literal("Could not find player " + targetName + " in the tournament."));
                                    }
                                    return 1;
                                })
                        )
                )
        );
    }

    private static void executeStart(CommandSourceStack source, String tier) {
        if (source.getEntity() instanceof ServerPlayer player) {
            player.closeContainer();
            TournamentManager.forceStartRaffle(player, tier);
        } else {
            if (TournamentManager.getQueueSize(tier) > 0) {
                TournamentManager.forceStartRaffle(source.getServer().getPlayerList().getPlayers().get(0), tier);
            } else {
                source.sendFailure(Component.literal("Cannot force start: No players in " + tier.toUpperCase() + " queue."));
            }
        }
    }
}