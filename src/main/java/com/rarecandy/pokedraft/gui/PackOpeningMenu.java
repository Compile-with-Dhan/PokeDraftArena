package com.rarecandy.pokedraft.gui;

import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.draft.DraftEngine;
import com.rarecandy.pokedraft.draft.DraftSession;
import com.rarecandy.pokedraft.util.ServerTaskScheduler;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PackOpeningMenu {

    private static final Map<UUID, ServerTaskScheduler.ScheduledTask> OPENING_TASKS = new ConcurrentHashMap<>();

    private PackOpeningMenu() {
    }

    public static void open(ServerPlayer player) {
        UUID uuid = player.getUUID();
        DraftSession session = DraftEngine.getSession(uuid);
        boolean isReroll = session != null && session.isRerollActive();
        if (session == null || (session.isCompleted() && !isReroll)) {
            DraftBoardMenu.open(player);
            return;
        }

        cancelTask(uuid);
        DraftEngine.openPack(uuid);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SimpleContainer container = new SimpleContainer(54);
        ItemStack bg = theme.buildFiller();
        for (int i = 0; i < 54; i++) {
            container.setItem(i, bg.copy());
        }

        boolean isCaptain = !isReroll && session.getCurrentSlot() == 0;
        GuiThemeConfig.IconSpec packIcon = theme.useResourcePack
                ? theme.boosterPack
                : (isCaptain ? theme.captainCapsule : theme.activeStandardCapsule);

        String packTitle = isReroll
                ? "§b§lRerolling Slot #" + (session.getActiveRerollTargetSlot() + 1) + "..."
                : (isCaptain ? "§6§lOpening Captain Pack..." : "§b§lOpening Booster Pack...");
        container.setItem(22, theme.buildIcon(
                packIcon,
                Component.literal(packTitle),
                List.of(Component.literal("§7Revealing 3 Pokemon choices!")),
                isCaptain || isReroll,
                false
        ));

        SafeContainerMenu.open(
                player,
                container,
                theme.packOpening.resolve(theme.useResourcePack),
                (slotId, clickType) -> {
                },
                manual -> {
                    cancelTask(uuid);
                    if (manual) {
                        DraftSession active = DraftEngine.getSession(uuid);
                        if (active != null && active.isRerollActive()) {
                            DraftEngine.cancelSlotReroll(uuid);
                            player.sendSystemMessage(Component.literal("§e[PokeDraft] Reroll cancelled; kept your previous Pokemon."));
                        } else {
                            TournamentManager.notifyManualDraftClose(player);
                        }
                    }
                }
        );

        final int totalTicks = theme.packOpeningTicks > 0 ? theme.packOpeningTicks : 42;
        final int[] tick = {0};
        ServerTaskScheduler.ScheduledTask task = ServerTaskScheduler.scheduleRepeating(0, 1, scheduled -> {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            ServerPlayer current = server != null ? server.getPlayerList().getPlayer(uuid) : null;
            DraftSession activeSession = DraftEngine.getSession(uuid);
            if (current == null
                    || activeSession == null
                    || (activeSession.isCompleted() && !activeSession.isRerollActive())
                    || !TournamentManager.tournamentLocked) {
                scheduled.cancel();
                OPENING_TASKS.remove(uuid);
                return;
            }

            if (tick[0] == 0) {
                current.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.MASTER, 0.9F, 1.15F);
            } else if (tick[0] == 10) {
                current.playNotifySound(SoundEvents.SHEEP_SHEAR, SoundSource.MASTER, 0.8F, 1.5F);
                current.playNotifySound(SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.MASTER, 0.55F, 1.4F);
            } else if (tick[0] == 22) {
                current.playNotifySound(SoundEvents.ENDER_EYE_LAUNCH, SoundSource.MASTER, 0.55F, 1.35F);
                current.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.MASTER, 0.75F, 1.25F);
            } else if (tick[0] == 36) {
                current.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.MASTER, 0.95F, 1.5F);
                current.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.MASTER, 0.85F, 1.35F);
            }

            if (tick[0] >= totalTicks) {
                scheduled.cancel();
                OPENING_TASKS.remove(uuid);
                SafeContainerMenu.markInternalTransition(uuid);
                PackSelectionMenu.open(current);
                return;
            }
            tick[0]++;
        });
        OPENING_TASKS.put(uuid, task);
    }

    public static void cancelTask(UUID uuid) {
        ServerTaskScheduler.ScheduledTask existing = OPENING_TASKS.remove(uuid);
        if (existing != null) {
            existing.cancel();
        }
    }
}
