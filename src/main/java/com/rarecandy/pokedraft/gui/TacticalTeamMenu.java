package com.rarecandy.pokedraft.gui;

import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.draft.DraftEngine;
import com.rarecandy.pokedraft.draft.DraftSession;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.draft.DraftedSlot;
import com.rarecandy.pokedraft.gui.studio.StudioUiHelper;
import com.rarecandy.pokedraft.match.BracketManager;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TacticalTeamMenu {

    private static final int[] TEAM_SLOTS = {10, 12, 13, 14, 15, 16};
    private static final int[] CREST_SLOTS = {19, 21, 22, 23, 24, 25};
    private static final int SLOT_TEAM_SUMMARY = 0;
    private static final int SLOT_REROLL_TOKENS = 8;
    private static final int SLOT_CHEM_CORE = 31;
    private static final int SLOT_LEAD_CROWN = 46;
    private static final int[] REROLL_SLOTS = {48, 49, 50};
    private static final int SLOT_CLOSE = 52;

    private static final class ConsoleState {
        final SimpleContainer container;
        int selectedSlotIndex = -1;

        ConsoleState(SimpleContainer container) {
            this.container = container;
        }
    }

    private static final Map<UUID, ConsoleState> OPEN_MENUS = new ConcurrentHashMap<>();

    private TacticalTeamMenu() {
    }

    public static void open(ServerPlayer player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUUID();
        DraftSession session = DraftEngine.getSession(uuid);
        PlayerData data = TournamentManager.activeTournamentPlayers.get(uuid);
        if (session == null && data == null) {
            player.sendSystemMessage(Component.literal("§cYou do not have an active PokeDraft squad."));
            return;
        }
        if (session != null && session.isCompleted()) {
            DraftEngine.normalizeLeadToZero(session);
        }

        SimpleContainer container = new SimpleContainer(54);
        ConsoleState state = new ConsoleState(container);
        OPEN_MENUS.put(uuid, state);
        render(player, state);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.tacticalTeamTitle.resolve(theme.useResourcePack),
                (slotId, button, clickType) -> handleClick(player, state, slotId),
                manual -> OPEN_MENUS.remove(uuid)
        );
    }

    public static void remove(UUID uuid) {
        if (uuid != null) {
            OPEN_MENUS.remove(uuid);
        }
    }

    public static void refreshAllOpen() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        for (Map.Entry<UUID, ConsoleState> entry : new ArrayList<>(OPEN_MENUS.entrySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null) {
                render(player, entry.getValue());
                SafeContainerMenu.refresh(player);
            } else {
                OPEN_MENUS.remove(entry.getKey());
            }
        }
    }

    private static void render(ServerPlayer player, ConsoleState state) {
        UUID uuid = player.getUUID();
        DraftSession session = DraftEngine.getSession(uuid);
        PlayerData data = TournamentManager.activeTournamentPlayers.get(uuid);
        GuiThemeConfig theme = ConfigManager.guiTheme;
        SimpleContainer container = state.container;

        StudioUiHelper.fillBackground(container, theme);

        boolean draftComplete = session != null && session.isCompleted();
        boolean matchLocked = BracketManager.isPlayerInMatchCountdownOrBattle(uuid);
        boolean canEdit = draftComplete && !matchLocked;
        DraftedSlot[] roster = session != null ? session.getRoster() : new DraftedSlot[6];

        if (!canEdit || (state.selectedSlotIndex >= 0 && (state.selectedSlotIndex >= 6 || roster[state.selectedSlotIndex] == null))) {
            state.selectedSlotIndex = -1;
        }

        int boostedSlots = 0;
        Set<String> allSynergies = new LinkedHashSet<>();
        List<String> tierBoostLines = new ArrayList<>();

        for (int i = 0; i < 6; i++) {
            DraftedSlot slot = roster[i];
            if (slot != null && slot.getPokemon() != null) {
                if (slot.getChemistryStacks() > 0) {
                    boostedSlots++;
                    allSynergies.addAll(slot.getActiveSynergies());
                    tierBoostLines.add("§7- §f" + PixelmonCompat.getSlotSpeciesName(slot) + "§7: "
                            + GuiThemeConfig.tierLegacyColor(slot.getBaseTier()) + GuiThemeConfig.tierDisplayName(slot.getBaseTier())
                            + " §f-> " + GuiThemeConfig.tierLegacyColor(slot.getEffectiveTier()) + GuiThemeConfig.tierDisplayName(slot.getEffectiveTier()));
                }

                boolean selected = state.selectedSlotIndex == i;
                DraftTier effTier = slot.getEffectiveTier();
                String tierColor = GuiThemeConfig.tierLegacyColor(effTier);
                String speciesName = PixelmonCompat.getSlotSpeciesName(slot);
                String slotTag = i == 0 ? "§6[LEAD] " : "§7[#" + (i + 1) + "] ";
                String captainTag = slot.isCaptain() ? "§6★ CAPTAIN §8| " : "";
                String title = (selected ? "§e§l▶ " : "") + slotTag + captainTag + tierColor + "[" + GuiThemeConfig.tierDisplayName(effTier) + "] §f" + speciesName;

                List<Component> lore = new ArrayList<>();
                lore.add(Component.literal("§7Types: §f" + String.join(" / ", slot.getTypes()) + " §8(Gen " + slot.getGeneration() + ")"));
                lore.add(Component.literal("§7Role: " + (slot.isCaptain() ? "§6Team Captain (Locked from Reroll)" : "§bStandard Draft Pick")));
                lore.add(Component.literal("§7Base -> Effective: " + GuiThemeConfig.tierLegacyColor(slot.getBaseTier())
                        + GuiThemeConfig.tierDisplayName(slot.getBaseTier()) + " §7-> " + tierColor + GuiThemeConfig.tierDisplayName(effTier)));
                lore.add(Component.literal("§7Chemistry Upgrades: " + (slot.getChemistryStacks() > 0
                        ? "§3+" + slot.getChemistryStacks() + " §8(" + String.join(", ", slot.getActiveSynergies()) + ")"
                        : "§8None")));
                lore.add(Component.literal("§7Ability: §b" + PixelmonCompat.getSlotAbilityName(slot)));
                lore.add(Component.literal("§7Nature: §b" + PixelmonCompat.getSlotNatureName(slot)));
                lore.add(Component.literal("§7Held Item: §b" + PixelmonCompat.getSlotHeldItemName(slot)));
                lore.add(Component.literal("§7IVs: §f" + PixelmonCompat.getSlotIvSummary(slot)));
                lore.add(Component.literal("§7EVs: §f" + PixelmonCompat.getSlotEvSummary(slot)));
                lore.add(Component.literal("§eMoves:"));
                for (String move : PixelmonCompat.getSlotMoveNames(slot)) {
                    lore.add(Component.literal("§7- §a" + move));
                }
                lore.add(Component.literal(" "));
                if (!canEdit) {
                    lore.add(Component.literal("§cEdits locked during match countdown/battle."));
                } else if (selected) {
                    lore.add(Component.literal("§e§lSELECTED: §7Click another slot to swap order,"));
                    lore.add(Component.literal("§7click again to deselect" + (!slot.isCaptain() ? ", or click REROLL!" : ".")));
                } else {
                    lore.add(Component.literal("§eClick to select (swap battle order" + (!slot.isCaptain() ? " or reroll" : "") + ")."));
                }

                ItemStack sprite = PixelmonCompat.getSlotSprite(slot);
                if (sprite.isEmpty()) {
                    sprite = StudioUiHelper.socketItemButton(theme, "minecraft:paper", title, List.of(), false);
                }
                container.setItem(TEAM_SLOTS[i], theme.applyTooltip(
                        sprite,
                        Component.literal(title),
                        lore,
                        selected || slot.getChemistryStacks() > 0 || PixelmonCompat.isSlotShiny(slot)
                ));

                boolean boosted = slot.getChemistryStacks() > 0;
                GuiThemeConfig.IconSpec crestSpec = boosted ? theme.chemistryBoostCrest : theme.getTierIcon(effTier);
                container.setItem(CREST_SLOTS[i], theme.buildIcon(
                        crestSpec,
                        Component.literal(tierColor + "§l" + GuiThemeConfig.tierDisplayName(effTier) + " Crest"
                                + (boosted ? " §3(▲ +" + slot.getChemistryStacks() + ")" : "")),
                        List.of(
                                Component.literal("§7Pokemon: §f" + speciesName),
                                Component.literal("§7Battle Position: " + (i == 0 ? "§6#1 (Lead)" : "§f#" + (i + 1)))
                        ),
                        boosted || effTier == DraftTier.APEX,
                        false
                ));
            } else {
                container.setItem(TEAM_SLOTS[i], theme.buildIcon(
                        theme.emptyRosterSlot,
                        Component.literal("§8Battle Slot #" + (i + 1) + " Empty"),
                        List.of(Component.literal("§7No drafted Pokemon in this slot.")),
                        false,
                        false
                ));
                container.setItem(CREST_SLOTS[i], ItemStack.EMPTY);
            }
        }

        String cupName = data != null
                ? TournamentManager.getCupDisplayName(data.getBetTier())
                : TournamentManager.getCupDisplayName(TournamentManager.activeTier);
        container.setItem(SLOT_TEAM_SUMMARY, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:nether_star",
                "§6§lSquad Summary",
                List.of(
                        "§7Cup Tier: §e" + cupName,
                        "§7Chemistry Tier-Ups: §b" + boostedSlots + " Pokemon",
                        "§7Battle Status: " + (draftComplete ? "§aReady (6/6 Drafted)" : "§eDrafting"),
                        "§7Edit Lock: " + (matchLocked ? "§cLocked (Match Active)" : "§aOpen (Swap & Reroll Allowed)")
                ),
                canEdit
        ));

        int maxTokens = Math.max(0, ConfigManager.draftRerollTokens);
        int remainingTokens = data != null ? data.getRemainingRerollTokens() : 0;
        if (maxTokens <= 0) {
            container.setItem(SLOT_REROLL_TOKENS, StudioUiHelper.socketItemButton(
                    theme,
                    "minecraft:gray_dye",
                    "§8§lReroll Tokens: Disabled",
                    List.of(
                            "§7Tactical rerolls are currently disabled",
                            "§7in server configuration (draftRerollTokens: 0)."
                    ),
                    false
            ));
        } else {
            container.setItem(SLOT_REROLL_TOKENS, StudioUiHelper.socketItemButton(
                    theme,
                    remainingTokens > 0 ? "minecraft:emerald" : "minecraft:gray_dye",
                    (remainingTokens > 0 ? "§a§l" : "§c§l") + "Reroll Tokens: §f" + remainingTokens + " / " + maxTokens,
                    List.of(
                            "§7Select a non-Captain Pokemon and",
                            "§7click REROLL to roll 3 fresh choices.",
                            " ",
                            "§8Remaining: " + remainingTokens + " of " + maxTokens
                    ),
                    remainingTokens > 0
            ));
        }

        List<Component> coreLore = new ArrayList<>();
        if (allSynergies.isEmpty()) {
            coreLore.add(Component.literal("§7No active Type or Generation synergies."));
        } else {
            coreLore.add(Component.literal("§3Active Synergies (§f" + allSynergies.size() + "§3):"));
            for (String syn : allSynergies) {
                coreLore.add(Component.literal("§7- §b" + syn));
            }
            if (!tierBoostLines.isEmpty()) {
                coreLore.add(Component.literal(" "));
                coreLore.add(Component.literal("§aTier Upgrades:"));
                for (String boostLine : tierBoostLines) {
                    coreLore.add(Component.literal(boostLine));
                }
            }
        }
        container.setItem(SLOT_CHEM_CORE, theme.buildIcon(
                theme.chemistryCore,
                Component.literal("§3§lChemistry Core"),
                coreLore,
                !allSynergies.isEmpty(),
                false
        ));

        String leadName = (roster[0] != null) ? PixelmonCompat.getSlotSpeciesName(roster[0]) : "None";
        container.setItem(SLOT_LEAD_CROWN, theme.buildIcon(
                theme.leadCrown,
                Component.literal("§6§lActive Lead: §f" + leadName),
                List.of(
                        Component.literal("§7Battle Slot #1 enters the arena first."),
                        Component.literal("§7Swap any Pokemon into Slot #1 to change Lead.")
                ),
                true,
                false
        ));

        boolean canRerollNow = canEdit && maxTokens > 0 && remainingTokens > 0;
        String selectedLabel = "None Selected";
        if (state.selectedSlotIndex >= 0 && roster[state.selectedSlotIndex] != null) {
            selectedLabel = PixelmonCompat.getSlotSpeciesName(roster[state.selectedSlotIndex])
                    + (roster[state.selectedSlotIndex].isCaptain() ? " §c(Captain - Locked)" : " §a(Eligible)");
        }
        List<Component> rerollLore = List.of(
                Component.literal("§7Tokens: §f" + (maxTokens <= 0 ? "Disabled" : remainingTokens + " / " + maxTokens)),
                Component.literal("§7Selected Slot: §e" + selectedLabel),
                Component.literal(" "),
                Component.literal(canRerollNow
                        ? "§eSelect a non-Captain Pokemon, then click to REROLL!"
                        : "§cReroll currently unavailable.")
        );
        ItemStack rerollIcon = theme.buildIcon(
                new GuiThemeConfig.IconSpec("minecraft:gold_block", 9000, canRerollNow),
                Component.literal(canRerollNow ? "§a§lREROLL SELECTED POKEMON" : "§7§lREROLL (UNAVAILABLE)"),
                rerollLore,
                canRerollNow,
                true
        );
        for (int rSlot : REROLL_SLOTS) {
            container.setItem(rSlot, rerollIcon.copy());
        }

        container.setItem(SLOT_CLOSE, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:crimson_door",
                "§c§lClose Squad Console",
                List.of("§7Close your Tactical Squad menu."),
                false
        ));
    }

    private static void handleClick(ServerPlayer player, ConsoleState state, int slotId) {
        if (slotId == SLOT_CLOSE) {
            StudioUiHelper.playClick(player);
            SafeContainerMenu.closeSafely(player);
            return;
        }

        UUID uuid = player.getUUID();
        DraftSession session = DraftEngine.getSession(uuid);
        PlayerData data = TournamentManager.activeTournamentPlayers.get(uuid);
        boolean matchLocked = BracketManager.isPlayerInMatchCountdownOrBattle(uuid);

        for (int rSlot : REROLL_SLOTS) {
            if (slotId == rSlot) {
                handleRerollClick(player, state, session, data, matchLocked);
                return;
            }
        }

        int clickedRosterIndex = -1;
        for (int i = 0; i < TEAM_SLOTS.length; i++) {
            if (TEAM_SLOTS[i] == slotId) {
                clickedRosterIndex = i;
                break;
            }
        }
        if (clickedRosterIndex < 0) {
            return;
        }

        if (matchLocked) {
            StudioUiHelper.playError(player);
            player.sendSystemMessage(Component.literal("§c[PokeDraft] Team edits are locked during match countdown and battle."));
            return;
        }
        if (session == null || !session.isCompleted()) {
            StudioUiHelper.playError(player);
            return;
        }
        DraftedSlot clickedSlot = session.getRoster()[clickedRosterIndex];
        if (clickedSlot == null) {
            return;
        }

        if (state.selectedSlotIndex < 0) {
            state.selectedSlotIndex = clickedRosterIndex;
            player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.MASTER, 0.7F, 1.25F);
            render(player, state);
            SafeContainerMenu.refresh(player);
        } else if (state.selectedSlotIndex == clickedRosterIndex) {
            state.selectedSlotIndex = -1;
            player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.MASTER, 0.6F, 0.9F);
            render(player, state);
            SafeContainerMenu.refresh(player);
        } else {
            int first = state.selectedSlotIndex;
            if (DraftEngine.swapRosterSlots(uuid, first, clickedRosterIndex)) {
                state.selectedSlotIndex = -1;
                player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.MASTER, 0.9F, 1.3F);
                render(player, state);
                SafeContainerMenu.refresh(player);
            }
        }
    }

    private static void handleRerollClick(
            ServerPlayer player,
            ConsoleState state,
            DraftSession session,
            PlayerData data,
            boolean matchLocked
    ) {
        if (ConfigManager.draftRerollTokens <= 0) {
            StudioUiHelper.playError(player);
            player.sendSystemMessage(Component.literal("§c[PokeDraft] Tactical rerolls are disabled on this server."));
            return;
        }
        if (matchLocked) {
            StudioUiHelper.playError(player);
            player.sendSystemMessage(Component.literal("§c[PokeDraft] You cannot reroll while in match countdown or battle."));
            return;
        }
        if (session == null || !session.isCompleted()) {
            StudioUiHelper.playError(player);
            player.sendSystemMessage(Component.literal("§c[PokeDraft] Finish drafting all 6 slots before using a reroll token."));
            return;
        }
        if (data == null || data.getRemainingRerollTokens() <= 0) {
            StudioUiHelper.playError(player);
            player.sendSystemMessage(Component.literal("§c[PokeDraft] You have no reroll tokens remaining."));
            return;
        }
        if (state.selectedSlotIndex < 0 || state.selectedSlotIndex >= 6 || session.getRoster()[state.selectedSlotIndex] == null) {
            StudioUiHelper.playError(player);
            player.sendSystemMessage(Component.literal("§e[PokeDraft] Select a non-Captain Pokemon first, then click REROLL."));
            return;
        }
        DraftedSlot targetSlot = session.getRoster()[state.selectedSlotIndex];
        if (targetSlot.isCaptain()) {
            StudioUiHelper.playError(player);
            player.sendSystemMessage(Component.literal("§c[PokeDraft] The Captain Pokemon (★) cannot be rerolled. Select a non-Captain Pokemon."));
            return;
        }

        UUID uuid = player.getUUID();
        if (!DraftEngine.startSlotReroll(uuid, state.selectedSlotIndex)) {
            StudioUiHelper.playError(player);
            player.sendSystemMessage(Component.literal("§c[PokeDraft] Unable to roll replacement pack right now."));
            return;
        }

        data.consumeRerollToken();
        state.selectedSlotIndex = -1;
        OPEN_MENUS.remove(uuid);
        StudioUiHelper.playSuccess(player);
        SafeContainerMenu.markInternalTransition(uuid);
        PackOpeningMenu.open(player);
    }
}
