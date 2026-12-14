package com.rarecandy.pokedraft.gui;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.draft.DraftEngine;
import com.rarecandy.pokedraft.draft.DraftSession;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.draft.DraftedSlot;
import com.rarecandy.pokedraft.model.PlayerData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TeamPreviewMenu {

    private static final int[] OPPONENT_SLOTS = {10, 12, 13, 14, 15, 16};
    private static final int[] PLAYER_SLOTS = {37, 39, 40, 41, 42, 43};
    private static final Map<UUID, PreviewContext> OPEN_PREVIEWS = new ConcurrentHashMap<>();

    private TeamPreviewMenu() {
    }

    public static void open(
            ServerPlayer player,
            PlayerData selfData,
            PlayerData opponentData,
            String roundName,
            int remainingSeconds,
            boolean alreadyConfirmed,
            Runnable onConfirm
    ) {
        UUID uuid = player.getUUID();
        SimpleContainer container = new SimpleContainer(54);
        PreviewContext ctx = new PreviewContext(
                container,
                selfData,
                opponentData,
                roundName,
                remainingSeconds,
                alreadyConfirmed,
                onConfirm
        );
        OPEN_PREVIEWS.put(uuid, ctx);
        render(ctx);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.teamPreview.resolve(theme.useResourcePack),
                (slotId, clickType) -> handleClick(player, ctx, slotId),
                manual -> OPEN_PREVIEWS.remove(uuid)
        );
    }

    public static void updateCountdown(UUID playerId, int remainingSeconds, boolean confirmed) {
        PreviewContext ctx = OPEN_PREVIEWS.get(playerId);
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (ctx == null || server == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player == null) {
            OPEN_PREVIEWS.remove(playerId);
            return;
        }
        ctx.remainingSeconds = remainingSeconds;
        ctx.confirmed = confirmed;
        render(ctx);
        SafeContainerMenu.refresh(player);
    }

    public static void remove(UUID playerId) {
        OPEN_PREVIEWS.remove(playerId);
    }

    private static void render(PreviewContext ctx) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        ItemStack bg = theme.buildFiller();
        for (int i = 0; i < 54; i++) {
            ctx.container.setItem(i, bg.copy());
        }

        renderSquadRow(ctx.container, theme, ctx.opponentData, true, OPPONENT_SLOTS, -1);

        ctx.container.setItem(20, theme.buildIcon(
                theme.statusClock,
                Component.literal("§b§lMatch Countdown: §f" + TournamentManager.formatTimer(Math.max(0, ctx.remainingSeconds))),
                List.of(Component.literal("§7Battle starts early if both trainers confirm.")),
                false,
                true
        ));

        ctx.container.setItem(22, theme.buildIcon(
                theme.vsIcon,
                Component.literal("§c§lVS " + ctx.opponentData.getPlayerName()),
                List.of(Component.literal("§7Select your Lead Pokemon in Row 4!")),
                true,
                true
        ));

        ctx.container.setItem(24, theme.buildIcon(
                theme.roundBadge,
                Component.literal("§6§l" + ctx.roundName),
                List.of(Component.literal("§7Single Elimination Bracket")),
                false,
                true
        ));

        DraftSession selfSession = DraftEngine.getSession(ctx.selfData.getPlayerUUID());
        int leadSlot = selfSession != null ? selfSession.getLeadSlot() : 0;
        renderSquadRow(ctx.container, theme, ctx.selfData, false, PLAYER_SLOTS, leadSlot);

        ItemStack confirmStack;
        if (ctx.confirmed) {
            confirmStack = theme.buildIcon(
                    theme.lockTeamReady,
                    Component.literal("§a§lLead Confirmed!"),
                    List.of(Component.literal("§7Waiting for " + ctx.opponentData.getPlayerName() + "...")),
                    true,
                    true
            );
        } else {
            confirmStack = theme.buildIcon(
                    theme.confirmLead,
                    Component.literal("§a§lConfirm Lead & Ready"),
                    List.of(Component.literal("§7Click to lock in your Lead Pokemon.")),
                    true,
                    true
            );
        }
        for (int slot = 48; slot <= 50; slot++) {
            ctx.container.setItem(slot, confirmStack.copy());
        }
    }

    private static void renderSquadRow(
            SimpleContainer container,
            GuiThemeConfig theme,
            PlayerData data,
            boolean isOpponent,
            int[] targetSlots,
            int leadSlot
    ) {
        DraftSession session = DraftEngine.getSession(data.getPlayerUUID());
        DraftedSlot[] roster = session != null ? session.getRoster() : null;

        for (int i = 0; i < targetSlots.length; i++) {
            setSquadSlot(container, theme, roster, data, isOpponent, targetSlots[i], i, leadSlot);
        }
    }

    private static void setSquadSlot(
            SimpleContainer container,
            GuiThemeConfig theme,
            DraftedSlot[] roster,
            PlayerData data,
            boolean isOpponent,
            int containerSlot,
            int rosterIndex,
            int leadSlot
    ) {
        DraftedSlot slot = roster != null && rosterIndex < roster.length ? roster[rosterIndex] : null;
        Pokemon pokemon = slot != null ? slot.getPokemon() : data.getLockedPokemon().get(rosterIndex);
        if (pokemon == null) {
            container.setItem(containerSlot, theme.useResourcePack
                    ? ItemStack.EMPTY
                    : theme.buildIcon(
                    theme.emptyRosterSlot,
                    Component.literal("§8Empty Slot"),
                    List.of(),
                    false,
                    false
            ));
            return;
        }

        boolean isLead = !isOpponent && rosterIndex == leadSlot;
        DraftTier eff = slot != null ? slot.getEffectiveTier() : DraftTier.IRON;
        String speciesName = slot != null && slot.getSpecies() != null
                ? slot.getSpecies().getName()
                : PixelmonCompat.getPokemonName(pokemon);
        int gen = slot != null ? slot.getGeneration() : PixelmonCompat.getPokemonGeneration(pokemon);
        List<String> types = slot != null ? slot.getTypes() : PixelmonCompat.getPokemonTypes(pokemon);

        String title = (isLead ? "§e§l[LEAD] " : "")
                + GuiThemeConfig.tierLegacyColor(eff) + "[" + GuiThemeConfig.tierDisplayName(eff) + "] §f"
                + speciesName + " §7(Gen " + gen + ")";

        List<Component> lore = new ArrayList<>();
        lore.add(Component.literal("§7Types: §f" + String.join(" / ", types)));
        lore.add(Component.literal("§7Tier: " + GuiThemeConfig.tierLegacyColor(eff) + GuiThemeConfig.tierDisplayName(eff)));

        if (!isOpponent || ConfigManager.revealOpponentSets) {
            lore.add(Component.literal(" "));
            lore.add(Component.literal("§7Ability: §b" + PixelmonCompat.getAbilityName(pokemon)));
            lore.add(Component.literal("§7Nature: §b" + PixelmonCompat.getNatureName(pokemon)));
            lore.add(Component.literal("§7Held Item: §b" + PixelmonCompat.getHeldItemName(pokemon)));
            lore.add(Component.literal("§eMoves:"));
            for (String move : PixelmonCompat.getMoveNames(pokemon)) {
                lore.add(Component.literal("§7- §a" + move));
            }
        } else {
            lore.add(Component.literal("§8Opponent loadout hidden."));
        }

        if (!isOpponent) {
            lore.add(Component.literal(" "));
            lore.add(Component.literal(isLead ? "§eCurrently selected as Lead." : "§aClick to set as Lead!"));
        }

        ItemStack photo = PixelmonCompat.getPhotoItem(pokemon);
        container.setItem(containerSlot, theme.applyTooltip(photo, Component.literal(title), lore, isLead));
    }

    private static void handleClick(ServerPlayer player, PreviewContext ctx, int slotId) {
        if (slotId >= 48 && slotId <= 50 && !ctx.confirmed) {
            ctx.confirmed = true;
            player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.MASTER, 0.9F, 1.15F);
            render(ctx);
            SafeContainerMenu.refresh(player);
            if (ctx.onConfirm != null) {
                ctx.onConfirm.run();
            }
            return;
        }

        int targetRosterSlot = -1;
        for (int i = 0; i < PLAYER_SLOTS.length; i++) {
            if (PLAYER_SLOTS[i] == slotId) {
                targetRosterSlot = i;
                break;
            }
        }

        if (targetRosterSlot >= 0) {
            if (DraftEngine.setLeadSlot(player.getUUID(), targetRosterSlot)) {
                player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.MASTER, 0.7F, 1.2F);
                render(ctx);
                SafeContainerMenu.refresh(player);
            }
        }
    }

    private static final class PreviewContext {
        private final SimpleContainer container;
        private final PlayerData selfData;
        private final PlayerData opponentData;
        private final String roundName;
        private int remainingSeconds;
        private boolean confirmed;
        private final Runnable onConfirm;

        private PreviewContext(
                SimpleContainer container,
                PlayerData selfData,
                PlayerData opponentData,
                String roundName,
                int remainingSeconds,
                boolean confirmed,
                Runnable onConfirm
        ) {
            this.container = container;
            this.selfData = selfData;
            this.opponentData = opponentData;
            this.roundName = roundName;
            this.remainingSeconds = remainingSeconds;
            this.confirmed = confirmed;
            this.onConfirm = onConfirm;
        }
    }
}
