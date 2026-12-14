package com.rarecandy.pokedraft.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.rarecandy.pokedraft.compat.EconomyBridge;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.LoadoutRepository;
import com.rarecandy.pokedraft.config.ModPaths;
import com.rarecandy.pokedraft.config.ShowdownSetParser;
import com.rarecandy.pokedraft.db.DatabaseManager;
import com.rarecandy.pokedraft.draft.DraftEngine;
import com.rarecandy.pokedraft.draft.DraftSession;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.LobbyMenu;
import com.rarecandy.pokedraft.gui.TacticalTeamMenu;
import com.rarecandy.pokedraft.gui.TournamentManager;
import com.rarecandy.pokedraft.gui.studio.StudioHubMenu;
import com.rarecandy.pokedraft.match.BracketManager;
import com.rarecandy.pokedraft.match.TournamentScheduler;
import com.rarecandy.pokedraft.model.Arena;
import com.rarecandy.pokedraft.util.PermissionHelper;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TournamentCommand {

    private static final int MAX_IMPORT_BYTES = 256 * 1024;
    private static final HttpClient IMPORT_HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final SuggestionProvider<CommandSourceStack> TIER_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("low", "medium", "high"), builder);

    private static final SuggestionProvider<CommandSourceStack> DRAFT_TIER_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("iron", "emerald", "sapphire", "amethyst", "apex"), builder);

    private static final SuggestionProvider<CommandSourceStack> POINT_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("p1", "p2", "spec"), builder);

    private static final SuggestionProvider<CommandSourceStack> TOP_CATEGORY_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("wins", "tournaments", "elo", "earnings"), builder);

    private static final SuggestionProvider<CommandSourceStack> SCHEDULER_ACTION_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("status", "trigger", "toggle"), builder);

    private static final SuggestionProvider<CommandSourceStack> ARENA_SUGGESTIONS = (context, builder) -> {
        List<String> names = new ArrayList<>();
        for (Arena a : ConfigManager.arenas) {
            names.add(a.getName());
        }
        return SharedSuggestionProvider.suggest(names, builder);
    };

    private static final Command<CommandSourceStack> OPEN_ROOT = context -> {
        CommandSourceStack source = context.getSource();
        if (source.getEntity() instanceof ServerPlayer player) {
            if (!PermissionHelper.hasPermission(player, PermissionHelper.PLAY) && !PermissionHelper.hasAdminPermission(player)) {
                player.sendSystemMessage(Component.literal("§cYou do not have permission (" + PermissionHelper.PLAY + ") to use PokeDraft Arena."));
                return 0;
            }
            if (!TournamentManager.openActiveDraftMenu(player)) {
                LobbyMenu.open(player);
            }
        } else {
            source.sendSuccess(() -> Component.literal("§cThis command must be executed by a player."), false);
        }
        return 1;
    };

    private static boolean hasPlayerCommandAccess(CommandSourceStack source) {
        return PermissionHelper.hasPermission(source, PermissionHelper.PLAY) || PermissionHelper.hasAdminPermission(source);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralCommandNode<CommandSourceStack> root = dispatcher.register(Commands.literal("pokedraft")
                .requires(TournamentCommand::hasPlayerCommandAccess)
                .executes(OPEN_ROOT)
                .then(Commands.literal("draft")
                        .requires(TournamentCommand::hasPlayerCommandAccess)
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (!(source.getEntity() instanceof ServerPlayer player)) {
                                source.sendFailure(Component.literal("§cThis command must be executed by a player."));
                                return 0;
                            }
                            if (!TournamentManager.openActiveDraftMenu(player)) {
                                player.sendSystemMessage(Component.literal("§cYou are not currently in an active draft."));
                            }
                            return 1;
                        })
                )
                .then(Commands.literal("leave")
                        .requires(TournamentCommand::hasPlayerCommandAccess)
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (source.getEntity() instanceof ServerPlayer player) {
                                TournamentManager.leave(player);
                            } else {
                                source.sendFailure(Component.literal("§cThis command must be executed by a player."));
                            }
                            return 1;
                        })
                )
                .then(Commands.literal("status")
                        .requires(TournamentCommand::hasPlayerCommandAccess)
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            for (String line : TournamentManager.getStatusLines()) {
                                source.sendSuccess(() -> Component.literal(line), false);
                            }
                            return 1;
                        })
                )
                .then(Commands.literal("team")
                        .requires(TournamentCommand::hasPlayerCommandAccess)
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (!(source.getEntity() instanceof ServerPlayer player)) {
                                source.sendFailure(Component.literal("§cThis command must be executed by a player."));
                                return 0;
                            }
                            DraftSession session = DraftEngine.getSession(player.getUUID());
                            if (session != null && !session.isCompleted()) {
                                TournamentManager.openActiveDraftMenu(player);
                            } else if (TournamentManager.isPlayerInActiveTournament(player.getUUID())) {
                                TacticalTeamMenu.open(player);
                            } else {
                                player.sendSystemMessage(Component.literal("§cYou do not have an active PokeDraft squad."));
                            }
                            return 1;
                        })
                )
                .then(Commands.literal("bracket")
                        .requires(TournamentCommand::hasPlayerCommandAccess)
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (!TournamentManager.tournamentLocked || BracketManager.getCurrentRound() <= 0) {
                                source.sendSuccess(() -> Component.literal("§7No bracket is currently in progress."), false);
                                return 1;
                            }
                            for (String line : BracketManager.getBracketStatusLines()) {
                                source.sendSuccess(() -> Component.literal(line), false);
                            }
                            return 1;
                        })
                )
                .then(Commands.literal("countdown")
                        .requires(PermissionHelper::hasAdminPermission)
                        .then(Commands.argument("tier", StringArgumentType.string())
                                .suggests(TIER_SUGGESTIONS)
                                .executes(context -> {
                                    String tier = StringArgumentType.getString(context, "tier");
                                    TournamentManager.forceStartCountdown(context.getSource(), tier, ConfigManager.lobbyCountdownSeconds);
                                    return 1;
                                })
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(5, 3600))
                                        .executes(context -> {
                                            String tier = StringArgumentType.getString(context, "tier");
                                            int seconds = IntegerArgumentType.getInteger(context, "seconds");
                                            TournamentManager.forceStartCountdown(context.getSource(), tier, seconds);
                                            return 1;
                                        })
                                )
                        )
                )
                .then(Commands.literal("start")
                        .requires(PermissionHelper::hasAdminPermission)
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
                        .requires(PermissionHelper::hasAdminPermission)
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            source.sendSuccess(() -> Component.literal("§6--- Registered Arenas ---"), false);
                            for (Arena a : ConfigManager.arenas) {
                                String specFlag = a.hasSpec() ? " §a[Spec Ready]" : " §8[No Spec]";
                                source.sendSuccess(() -> Component.literal("§e" + a.getName() + " §7- In Use: " + (a.isInUse() ? "§cYes" : "§aNo") + specFlag), false);
                            }
                            return 1;
                        })
                )
                .then(Commands.literal("reload")
                        .requires(PermissionHelper::hasAdminPermission)
                        .executes(context -> {
                            ConfigManager.loadConfig();
                            EconomyBridge.init();
                            TournamentScheduler.resetIntervalBaseline();
                            LobbyMenu.refreshAllOpen();
                            context.getSource().sendSuccess(() -> Component.literal("§a[PokeDraft] Configuration reloaded successfully! (Economy: " + EconomyBridge.getActiveProviderLabel() + ")"), true);
                            return 1;
                        })
                )
                .then(Commands.literal("editor")
                        .requires(PermissionHelper::hasAdminPermission)
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (!(source.getEntity() instanceof ServerPlayer player)) {
                                source.sendFailure(Component.literal("§cThis command must be executed by a player."));
                                return 0;
                            }
                            StudioHubMenu.open(player);
                            return 1;
                        })
                )
                .then(Commands.literal("cancel")
                        .requires(PermissionHelper::hasAdminPermission)
                        .executes(context -> {
                            TournamentManager.adminCancelTournament(context.getSource());
                            return 1;
                        })
                )
                .then(Commands.literal("import")
                        .requires(PermissionHelper::hasAdminPermission)
                        .then(Commands.argument("tier", StringArgumentType.word())
                                .suggests(DRAFT_TIER_SUGGESTIONS)
                                .then(Commands.literal("url")
                                        .then(Commands.argument("url", StringArgumentType.greedyString())
                                                .executes(context -> executeImportUrl(
                                                        context.getSource(),
                                                        StringArgumentType.getString(context, "tier"),
                                                        StringArgumentType.getString(context, "url")
                                                ))
                                        )
                                )
                                .then(Commands.literal("file")
                                        .then(Commands.argument("filename", StringArgumentType.string())
                                                .executes(context -> executeImportFile(
                                                        context.getSource(),
                                                        StringArgumentType.getString(context, "tier"),
                                                        StringArgumentType.getString(context, "filename")
                                                ))
                                        )
                                )
                        )
                )
                .then(Commands.literal("econdebug")
                        .requires(PermissionHelper::hasAdminPermission)
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            for (String line : EconomyBridge.getDiagnosticHeader()) {
                                source.sendSuccess(() -> Component.literal(line), false);
                            }
                            if (source.getEntity() instanceof ServerPlayer player) {
                                EconomyBridge.getBalance(player.getUUID()).whenComplete((bal, error) -> {
                                    MinecraftServer server = source.getServer();
                                    if (server != null) {
                                        server.execute(() -> {
                                            if (error != null || bal == null) {
                                                player.sendSystemMessage(Component.literal("§cLive Balance (" + player.getName().getString() + "): ERROR / null (check server console for stack trace)"));
                                            } else {
                                                player.sendSystemMessage(Component.literal("§7Live Balance (" + player.getName().getString() + "): §a" + ConfigManager.formatCurrency(bal.intValue()) + " §8(raw: " + bal.toPlainString() + ")"));
                                            }
                                        });
                                    }
                                });
                            }
                            return 1;
                        })
                )
                .then(Commands.literal("scheduler")
                        .requires(PermissionHelper::hasAdminPermission)
                        .then(Commands.argument("action", StringArgumentType.word())
                                .suggests(SCHEDULER_ACTION_SUGGESTIONS)
                                .executes(context -> {
                                    CommandSourceStack source = context.getSource();
                                    String action = StringArgumentType.getString(context, "action").toLowerCase(Locale.ROOT);
                                    switch (action) {
                                        case "status" -> {
                                            for (String line : TournamentScheduler.getStatusLines(source.getServer())) {
                                                source.sendSuccess(() -> Component.literal(line), false);
                                            }
                                        }
                                        case "trigger" -> {
                                            if (TournamentScheduler.triggerNow(source.getServer(), true)) {
                                                source.sendSuccess(() -> Component.literal("§aTriggered scheduled countdown!"), true);
                                            } else {
                                                source.sendFailure(Component.literal("§cCannot trigger scheduler while a tournament or countdown is already active."));
                                            }
                                        }
                                        case "toggle" -> {
                                            boolean nowEnabled = TournamentScheduler.toggleEnabled();
                                            source.sendSuccess(() -> Component.literal("§6[PokeDraft] Scheduler is now " + (nowEnabled ? "§aENABLED" : "§cDISABLED") + "§6."), true);
                                        }
                                        default -> source.sendFailure(Component.literal("§cUsage: /pokedraft scheduler <status|trigger|toggle>"));
                                    }
                                    return 1;
                                })
                        )
                )
                .then(Commands.literal("stats")
                        .requires(TournamentCommand::hasPlayerCommandAccess)
                        .executes(context -> executeStats(context.getSource(), null))
                        .then(Commands.argument("playerName", StringArgumentType.word())
                                .executes(context -> executeStats(context.getSource(), StringArgumentType.getString(context, "playerName")))
                        )
                )
                .then(Commands.literal("top")
                        .requires(TournamentCommand::hasPlayerCommandAccess)
                        .executes(context -> executeTop(context.getSource(), "wins"))
                        .then(Commands.argument("category", StringArgumentType.word())
                                .suggests(TOP_CATEGORY_SUGGESTIONS)
                                .executes(context -> executeTop(context.getSource(), StringArgumentType.getString(context, "category")))
                        )
                )
                .then(Commands.literal("spectate")
                        .requires(TournamentCommand::hasPlayerCommandAccess)
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (!(source.getEntity() instanceof ServerPlayer player)) {
                                source.sendFailure(Component.literal("§cOnly players can spectate matches."));
                                return 0;
                            }
                            BracketManager.spectateMatch(player, null);
                            return 1;
                        })
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(context -> {
                                    CommandSourceStack source = context.getSource();
                                    if (!(source.getEntity() instanceof ServerPlayer player)) {
                                        source.sendFailure(Component.literal("§cOnly players can spectate matches."));
                                        return 0;
                                    }
                                    String target = StringArgumentType.getString(context, "target");
                                    if ("leave".equalsIgnoreCase(target)) {
                                        BracketManager.leaveSpectate(player, false);
                                    } else {
                                        BracketManager.spectateMatch(player, target);
                                    }
                                    return 1;
                                })
                        )
                )
                .then(Commands.literal("deletearena")
                        .requires(PermissionHelper::hasAdminPermission)
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .suggests(ARENA_SUGGESTIONS)
                                .executes(context -> {
                                    String name = StringArgumentType.getString(context, "name");
                                    boolean removed = ConfigManager.arenas.removeIf(a -> a.getName().equalsIgnoreCase(name));

                                    if (removed) {
                                        ConfigManager.saveConfig();
                                        context.getSource().sendSuccess(() -> Component.literal("§aSuccessfully deleted arena: " + name), true);
                                    } else {
                                        context.getSource().sendFailure(Component.literal("§cArena not found: " + name));
                                    }
                                    return 1;
                                })
                        )
                )
                .then(Commands.literal("setarena")
                        .requires(PermissionHelper::hasAdminPermission)
                        .then(Commands.argument("name", StringArgumentType.string())
                                .suggests(ARENA_SUGGESTIONS)
                                .then(Commands.argument("point", StringArgumentType.word())
                                        .suggests(POINT_SUGGESTIONS)
                                        .executes(context -> {
                                            CommandSourceStack source = context.getSource();
                                            if (source.getEntity() instanceof ServerPlayer player) {
                                                String name = StringArgumentType.getString(context, "name");
                                                String point = StringArgumentType.getString(context, "point").toLowerCase();

                                                if (!point.equals("p1") && !point.equals("p2") && !point.equals("spec")) {
                                                    source.sendFailure(Component.literal("§cPoint must be 'p1', 'p2', or 'spec'."));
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
                                                    boolean hasSpec = point.equals("spec") || existing.hasSpec();
                                                    double specX = point.equals("spec") ? x : existing.getSpecX();
                                                    double specY = point.equals("spec") ? y : existing.getSpecY();
                                                    double specZ = point.equals("spec") ? z : existing.getSpecZ();
                                                    String dim = point.equals("p1") ? dimension : existing.getDimension();

                                                    ConfigManager.arenas.add(new Arena(name, dim, p1x, p1y, p1z, p2x, p2y, p2z, hasSpec, specX, specY, specZ));
                                                } else {
                                                    double p1x = point.equals("p1") ? x : 0;
                                                    double p1y = point.equals("p1") ? y : 0;
                                                    double p1z = point.equals("p1") ? z : 0;
                                                    double p2x = point.equals("p2") ? x : 0;
                                                    double p2y = point.equals("p2") ? y : 0;
                                                    double p2z = point.equals("p2") ? z : 0;
                                                    boolean hasSpec = point.equals("spec");
                                                    double specX = point.equals("spec") ? x : 0;
                                                    double specY = point.equals("spec") ? y : 0;
                                                    double specZ = point.equals("spec") ? z : 0;

                                                    ConfigManager.arenas.add(new Arena(name, dimension, p1x, p1y, p1z, p2x, p2y, p2z, hasSpec, specX, specY, specZ));
                                                }

                                                ConfigManager.saveConfig();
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
                        .requires(PermissionHelper::hasAdminPermission)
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
        dispatcher.register(Commands.literal("draft").executes(OPEN_ROOT).redirect(root));
        dispatcher.register(Commands.literal("pd").executes(OPEN_ROOT).redirect(root));
    }

    private static int executeStats(CommandSourceStack source, String targetName) {
        DatabaseManager.PlayerStats stats = null;
        String resolvedName = targetName;
        if (targetName == null || targetName.isBlank()) {
            if (!(source.getEntity() instanceof ServerPlayer player)) {
                source.sendFailure(Component.literal("§cSpecify a player name from console."));
                return 0;
            }
            resolvedName = player.getName().getString();
            stats = DatabaseManager.getStats(player.getUUID());
        } else {
            ServerPlayer online = source.getServer() != null ? source.getServer().getPlayerList().getPlayerByName(targetName) : null;
            if (online != null) {
                resolvedName = online.getName().getString();
                stats = DatabaseManager.getStats(online.getUUID());
            }
            if (stats == null) {
                stats = DatabaseManager.findStatsByName(targetName);
                if (stats != null && stats.playerName() != null) {
                    resolvedName = stats.playerName();
                }
            }
        }

        int wins = stats != null ? stats.matchesWon() : 0;
        int losses = stats != null ? stats.matchesLost() : 0;
        double winRate = stats != null ? stats.getWinRatePercent() : 0.0;
        int cupsWon = stats != null ? stats.tournamentsWon() : 0;
        int cupsPlayed = stats != null ? stats.tournamentsPlayed() : 0;
        int elo = stats != null ? stats.elo() : 1000;
        int streak = stats != null ? stats.currentStreak() : 0;
        int bestStreak = stats != null ? stats.bestStreak() : 0;
        long earnings = stats != null ? stats.totalEarnings() : 0L;

        final String header = "§6--- PokeDraft Stats: §e" + resolvedName + " §6---";
        source.sendSuccess(() -> Component.literal(header), false);
        source.sendSuccess(() -> Component.literal("§7Matches: §a" + wins + "W §7/ §c" + losses + "L §8(" + String.format(Locale.ROOT, "%.1f", winRate) + "% Win Rate)"), false);
        source.sendSuccess(() -> Component.literal("§7Tournaments: §e" + cupsWon + " Won §7/ §f" + cupsPlayed + " Played"), false);
        source.sendSuccess(() -> Component.literal("§7ELO Rating: §b" + elo + " §7| Streak: §6" + streak + " §8(Best: " + bestStreak + ")"), false);
        source.sendSuccess(() -> Component.literal("§7Total Earnings: §a" + ConfigManager.formatCurrency(earnings)), false);
        return 1;
    }

    private static int executeTop(CommandSourceStack source, String rawCategory) {
        String cat = rawCategory == null ? "wins" : rawCategory.trim().toLowerCase(Locale.ROOT);
        List<DatabaseManager.PlayerStats> rows = DatabaseManager.getLeaderboard(cat);
        String label = switch (cat) {
            case "tournaments", "cups", "wins_tournaments" -> "Tournaments Won";
            case "elo", "rating" -> "ELO Rating";
            case "earnings", "money", "cash" -> "Total Earnings";
            default -> "Match Wins";
        };

        source.sendSuccess(() -> Component.literal("§6--- PokeDraft Top 10 (" + label + ") ---"), false);
        if (rows.isEmpty()) {
            source.sendSuccess(() -> Component.literal("§7No recorded matches yet."), false);
            return 1;
        }
        for (int i = 0; i < rows.size(); i++) {
            DatabaseManager.PlayerStats row = rows.get(i);
            int rank = i + 1;
            String valueStr = switch (cat) {
                case "tournaments", "cups", "wins_tournaments" -> row.tournamentsWon() + " Cups §8(" + row.matchesWon() + "W/" + row.matchesLost() + "L)";
                case "elo", "rating" -> row.elo() + " ELO §8(" + row.matchesWon() + "W/" + row.matchesLost() + "L)";
                case "earnings", "money", "cash" -> ConfigManager.formatCurrency(row.totalEarnings()) + " §8(" + row.tournamentsWon() + " Cups)";
                default -> row.matchesWon() + "W §8(" + row.matchesLost() + "L, " + row.elo() + " ELO)";
            };
            String line = "§e#" + rank + " §f" + row.playerName() + " §7- §a" + valueStr;
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return 1;
    }

    private static void executeStart(CommandSourceStack source, String tier) {
        if (source.getEntity() instanceof ServerPlayer player) {
            player.closeContainer();
            TournamentManager.forceStartTournament(source, tier);
        } else {
            if (TournamentManager.getQueueSize(tier) > 0) {
                TournamentManager.forceStartTournament(source, tier);
            } else {
                source.sendFailure(Component.literal("Cannot force start: No players in " + tier.toUpperCase() + " queue."));
            }
        }
    }

    private static DraftTier parseDraftTierStrict(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String needle = raw.trim().toLowerCase(Locale.ROOT);
        for (DraftTier tier : DraftTier.values()) {
            if (tier.getKey().equals(needle)) {
                return tier;
            }
        }
        return null;
    }

    private static String normalizeImportUrl(String rawUrl) {
        if (rawUrl == null) {
            return null;
        }
        String trimmed = rawUrl.trim();
        if (!trimmed.toLowerCase(Locale.ROOT).startsWith("https://")) {
            return null;
        }
        if (trimmed.contains("pokepast.es/")) {
            int qIdx = trimmed.indexOf('?');
            String base = qIdx >= 0 ? trimmed.substring(0, qIdx) : trimmed;
            if (!base.endsWith("/raw") && !base.endsWith("/raw/")) {
                if (base.endsWith("/")) {
                    base = base + "raw";
                } else {
                    base = base + "/raw";
                }
            }
            return base;
        }
        if (trimmed.contains("pastebin.com/") && !trimmed.contains("pastebin.com/raw/")) {
            int idx = trimmed.indexOf("pastebin.com/");
            String prefix = trimmed.substring(0, idx + "pastebin.com/".length());
            String rest = trimmed.substring(idx + "pastebin.com/".length());
            if (!rest.isEmpty()) {
                return prefix + "raw/" + rest;
            }
        }
        return trimmed;
    }

    private static int executeImportUrl(CommandSourceStack source, String rawTier, String rawUrl) {
        DraftTier tier = parseDraftTierStrict(rawTier);
        if (tier == null) {
            source.sendFailure(Component.literal("§cInvalid draft tier. Use: iron, emerald, sapphire, amethyst, apex."));
            return 0;
        }
        String normalizedUrl = normalizeImportUrl(rawUrl);
        if (normalizedUrl == null) {
            source.sendFailure(Component.literal("§cImport URL must use https:// (e.g. https://pokepast.es/<id> or https://pastebin.com/<id>)."));
            return 0;
        }
        URI uri;
        try {
            uri = URI.create(normalizedUrl);
        } catch (Exception e) {
            source.sendFailure(Component.literal("§cInvalid URL syntax."));
            return 0;
        }

        source.sendSuccess(() -> Component.literal("§e[PokeDraft] Fetching Showdown paste from " + normalizedUrl + "..."), false);
        HttpRequest req = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", "PokeDraftArena/1.0")
                .GET()
                .build();

        IMPORT_HTTP_CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofByteArray())
                .whenComplete((response, error) -> {
                    MinecraftServer server = source.getServer();
                    if (server == null) {
                        return;
                    }
                    server.execute(() -> {
                        if (error != null) {
                            source.sendFailure(Component.literal("§c[PokeDraft] Failed to fetch URL: " + error.getMessage()));
                            return;
                        }
                        if (response.statusCode() < 200 || response.statusCode() >= 300) {
                            source.sendFailure(Component.literal("§c[PokeDraft] Remote server returned HTTP " + response.statusCode() + "."));
                            return;
                        }
                        byte[] body = response.body();
                        if (body == null || body.length == 0) {
                            source.sendFailure(Component.literal("§c[PokeDraft] Remote response body was empty."));
                            return;
                        }
                        if (body.length > MAX_IMPORT_BYTES) {
                            source.sendFailure(Component.literal("§c[PokeDraft] Remote paste exceeds 256 KB size limit."));
                            return;
                        }
                        String rawText = new String(body, StandardCharsets.UTF_8);
                        importParsedSets(source, tier, rawText);
                    });
                });
        return 1;
    }

    private static int executeImportFile(CommandSourceStack source, String rawTier, String filename) {
        DraftTier tier = parseDraftTierStrict(rawTier);
        if (tier == null) {
            source.sendFailure(Component.literal("§cInvalid draft tier. Use: iron, emerald, sapphire, amethyst, apex."));
            return 0;
        }
        if (filename == null || filename.trim().isEmpty()
                || filename.contains("..")
                || filename.contains("/")
                || filename.contains("\\")) {
            source.sendFailure(Component.literal("§cInvalid filename. Place files inside config/pokedraft/imports/ and pass only the filename."));
            return 0;
        }

        Path importsDir = ModPaths.importsDir().toAbsolutePath().normalize();
        Path targetFile = importsDir.resolve(filename.trim()).normalize();
        if (!targetFile.startsWith(importsDir) || !Files.isRegularFile(targetFile)) {
            source.sendFailure(Component.literal("§cFile not found inside config/pokedraft/imports/: " + filename.trim()));
            return 0;
        }
        try {
            if (Files.size(targetFile) > MAX_IMPORT_BYTES) {
                source.sendFailure(Component.literal("§cImport file exceeds 256 KB size limit."));
                return 0;
            }
            String rawText = Files.readString(targetFile, StandardCharsets.UTF_8);
            importParsedSets(source, tier, rawText);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("§cFailed to read import file: " + e.getMessage()));
            return 0;
        }
    }

    private static void importParsedSets(CommandSourceStack source, DraftTier tier, String rawText) {
        List<LoadoutRepository.LoadoutEntry> parsed = ShowdownSetParser.parseSets(rawText);
        if (parsed.isEmpty()) {
            source.sendFailure(Component.literal("§c[PokeDraft] No valid Showdown sets were found in input."));
            return;
        }

        LoadoutRepository repo = LoadoutRepository.getDefault();
        int imported = 0;
        int skipped = 0;

        for (LoadoutRepository.LoadoutEntry entry : parsed) {
            if (!PixelmonCompat.isValidSpecies(entry.species)) {
                skipped++;
                continue;
            }
            String canonical = PixelmonCompat.resolveSpecies(entry.species)
                    .map(s -> s.getName())
                    .orElse(entry.species);
            entry.species = canonical;
            String preferredKey = (entry.form != null && !entry.form.isEmpty())
                    ? canonical + "_" + entry.form
                    : canonical;
            repo.putEntry(tier, preferredKey, entry);
            imported++;
        }

        final int importedCount = imported;
        final int skippedCount = skipped;
        String tierLabel = GuiThemeConfig.tierDisplayName(tier);
        source.sendSuccess(() -> Component.literal("§a[PokeDraft] Imported §e" + importedCount
                + " §asets into §f" + tierLabel + " §a(skipped §c" + skippedCount + " §ainvalid)."), true);
    }
}
