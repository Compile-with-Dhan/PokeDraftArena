package com.rarecandy.pokedraft.gui;

import com.rarecandy.pokedraft.util.ServerTaskScheduler;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class StudioChatInputManager {

    private static final int TIMEOUT_TICKS = 600;
    private static final Map<UUID, PendingPrompt> PENDING_PROMPTS = new ConcurrentHashMap<>();

    private record PendingPrompt(
            Consumer<String> onSubmit,
            Runnable onCancel,
            ServerTaskScheduler.ScheduledTask timeoutTask
    ) {
    }

    private StudioChatInputManager() {
    }

    public static void requestInput(
            ServerPlayer player,
            String promptMessage,
            Consumer<String> onSubmit,
            Runnable onCancel
    ) {
        if (player == null || onSubmit == null) {
            return;
        }
        UUID uuid = player.getUUID();
        cancelExisting(uuid);

        Runnable closePromptMenu = () -> {
            SafeContainerMenu.markInternalTransition(uuid);
            player.closeContainer();
        };
        if (player.server != null) {
            player.server.execute(closePromptMenu);
        } else {
            closePromptMenu.run();
        }

        player.sendSystemMessage(Component.literal("§6[Draft Studio] §e" + promptMessage));
        player.sendSystemMessage(Component.literal("§7Type your response in chat, or type §c\"cancel\" §7to abort §8(30s timeout)§7."));

        final PendingPrompt[] holder = new PendingPrompt[1];
        ServerTaskScheduler.ScheduledTask timeoutTask = ServerTaskScheduler.scheduleDelayed(TIMEOUT_TICKS, () -> {
            PendingPrompt expected = holder[0];
            if (expected != null && PENDING_PROMPTS.remove(uuid, expected)) {
                MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                if (server != null) {
                    ServerPlayer online = server.getPlayerList().getPlayer(uuid);
                    if (online != null) {
                        online.sendSystemMessage(Component.literal("§c[Draft Studio] Input prompt timed out."));
                    }
                    if (onCancel != null) {
                        onCancel.run();
                    }
                }
            }
        });

        PendingPrompt prompt = new PendingPrompt(onSubmit, onCancel, timeoutTask);
        holder[0] = prompt;
        PENDING_PROMPTS.put(uuid, prompt);
    }

    public static boolean hasPendingPrompt(UUID uuid) {
        return uuid != null && PENDING_PROMPTS.containsKey(uuid);
    }

    public static void cancelPrompt(UUID uuid) {
        if (uuid != null) {
            cancelExisting(uuid);
        }
    }

    public static void clearAll() {
        for (PendingPrompt prompt : PENDING_PROMPTS.values()) {
            if (prompt.timeoutTask() != null) {
                prompt.timeoutTask().cancel();
            }
        }
        PENDING_PROMPTS.clear();
    }

    private static void cancelExisting(UUID uuid) {
        PendingPrompt prev = PENDING_PROMPTS.remove(uuid);
        if (prev != null && prev.timeoutTask() != null) {
            prev.timeoutTask().cancel();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onServerChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (player == null) {
            return;
        }
        UUID uuid = player.getUUID();
        PendingPrompt prompt = PENDING_PROMPTS.remove(uuid);
        if (prompt == null) {
            return;
        }

        event.setCanceled(true);
        if (prompt.timeoutTask() != null) {
            prompt.timeoutTask().cancel();
        }

        String raw = event.getRawText() != null ? event.getRawText().trim() : "";
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        Runnable handler = () -> {
            if (raw.equalsIgnoreCase("cancel") || raw.isEmpty()) {
                player.sendSystemMessage(Component.literal("§e[Draft Studio] Input cancelled."));
                if (prompt.onCancel() != null) {
                    prompt.onCancel().run();
                }
            } else {
                prompt.onSubmit().accept(raw);
            }
        };

        if (server != null) {
            server.execute(handler);
        } else {
            handler.run();
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelExisting(player.getUUID());
        }
    }
}
