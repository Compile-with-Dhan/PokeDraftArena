package com.rarecandy.pokedraft.gui;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.draft.DraftEngine;
import com.rarecandy.pokedraft.draft.DraftSession;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.draft.DraftedSlot;
import com.rarecandy.pokedraft.match.BracketManager;
import com.rarecandy.pokedraft.model.PlayerData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class TeamViewMenu {

    private static final int[] TEAM_SLOTS = {10, 11, 12, 14, 15, 16};

    private TeamViewMenu() {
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

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SimpleContainer container = new SimpleContainer(27);
        ItemStack bg = theme.buildIcon(theme.divider, Component.literal(" "), List.of(), false, false);
        for (int i = 0; i < 27; i++) {
            container.setItem(i, bg.copy());
        }

        Set<String> activeSynergies = new LinkedHashSet<>();
        int boostedCount = 0;
        int leadSlot = session != null ? session.getLeadSlot() : 0;

        if (session != null) {
            DraftedSlot[] roster = session.getRoster();
            for (int i = 0; i < 6; i++) {
                DraftedSlot slot = roster[i];
                if (slot == null || slot.getPokemon() == null) {
                    container.setItem(TEAM_SLOTS[i], theme.buildIcon(
                            theme.emptyRosterSlot,
                            Component.literal("§8Slot #" + (i + 1) + " - Empty"),
                            List.of(Component.literal("§7Not drafted yet.")),
                            false,
                            false
                    ));
                    continue;
                }
                if (slot.getChemistryStacks() > 0) {
                    boostedCount++;
                    activeSynergies.addAll(slot.getActiveSynergies());
                }
                container.setItem(TEAM_SLOTS[i], buildSlotStack(
                        theme,
                        slot.getPokemon(),
                        slot.getBaseTier(),
                        slot.getEffectiveTier(),
                        slot.getChemistryStacks(),
                        slot.getActiveSynergies(),
                        slot.getTypes(),
                        slot.getGeneration(),
                        i == leadSlot
                ));
            }
        } else {
            Map<Integer, Pokemon> locked = data.getLockedPokemon();
            for (int i = 0; i < 6; i++) {
                Pokemon pokemon = locked.get(i);
                if (pokemon == null) {
                    container.setItem(TEAM_SLOTS[i], theme.buildIcon(
                            theme.emptyRosterSlot,
                            Component.literal("§8Slot #" + (i + 1) + " - Empty"),
                            List.of(),
                            false,
                            false
                    ));
                    continue;
                }
                container.setItem(TEAM_SLOTS[i], buildSlotStack(
                        theme,
                        pokemon,
                        DraftTier.IRON,
                        DraftTier.IRON,
                        0,
                        List.of(),
                        PixelmonCompat.getPokemonTypes(pokemon),
                        PixelmonCompat.getPokemonGeneration(pokemon),
                        i == 0
                ));
            }
        }

        String cupName = data != null ? TournamentManager.getCupDisplayName(data.getBetTier()) : "PokeDraft";
        String roundLabel = BracketManager.getCurrentRound() > 0
                ? "Round " + BracketManager.getCurrentRound() + " (" + BracketManager.getCurrentRoundName() + ")"
                : "Awaiting Round 1";

        container.setItem(4, theme.buildIcon(
                theme.roundBadge,
                Component.literal("§6§lPokeDraft Squad Overview"),
                List.of(
                        Component.literal("§7Cup: §e" + cupName),
                        Component.literal("§7Stage: §b" + roundLabel),
                        Component.literal("§7Active Lead: §eSlot #" + (leadSlot + 1)),
                        Component.literal("§8Read-only preview while real party is safe")
                ),
                true,
                false
        ));

        List<Component> chemLore = new ArrayList<>();
        chemLore.add(Component.literal("§7Boosted Pokemon: §b" + boostedCount + "/6"));
        if (activeSynergies.isEmpty()) {
            chemLore.add(Component.literal("§8No active Type or Gen synergies."));
        } else {
            chemLore.add(Component.literal("§3Active Synergies:"));
            for (String syn : activeSynergies) {
                chemLore.add(Component.literal("§a  + " + syn));
            }
        }
        container.setItem(22, theme.buildIcon(
                theme.chemistryCore,
                Component.literal("§3§lTeam Chemistry Core"),
                chemLore,
                !activeSynergies.isEmpty(),
                false
        ));

        SafeContainerMenu.markInternalTransition(uuid);
        SafeContainerMenu.open(
                player,
                container,
                Component.literal("§6§lPokeDraft §8| §fDrafted Squad"),
                (slotId, clickType) -> {
                },
                manual -> {
                }
        );
    }

    private static ItemStack buildSlotStack(
            GuiThemeConfig theme,
            Pokemon pokemon,
            DraftTier baseTier,
            DraftTier effectiveTier,
            int stacks,
            List<String> synergies,
            List<String> types,
            int generation,
            boolean isLead
    ) {
        String tierColor = GuiThemeConfig.tierLegacyColor(effectiveTier);
        String name = (isLead ? "§e§l[LEAD] " : "") + tierColor + "[" + GuiThemeConfig.tierDisplayName(effectiveTier) + "] §f"
                + PixelmonCompat.getPokemonName(pokemon);

        List<Component> lore = new ArrayList<>();
        if (stacks > 0) {
            lore.add(Component.literal("§7Tier: " + GuiThemeConfig.tierLegacyColor(baseTier) + GuiThemeConfig.tierDisplayName(baseTier)
                    + " §7-> " + tierColor + "§l" + GuiThemeConfig.tierDisplayName(effectiveTier) + " §3(▲ +" + stacks + " CHEM)"));
            lore.add(Component.literal("§bSynergies: §f" + String.join(", ", synergies)));
        } else {
            lore.add(Component.literal("§7Tier: " + tierColor + GuiThemeConfig.tierDisplayName(effectiveTier)));
        }
        lore.add(Component.literal("§7Types: §f" + (types.isEmpty() ? "Normal" : String.join(" / ", types))
                + " §8| §7Gen §f" + generation));
        lore.add(Component.literal("§7Ability: §b" + PixelmonCompat.getAbilityName(pokemon)));
        lore.add(Component.literal("§7Nature: §a" + PixelmonCompat.getNatureName(pokemon)));
        lore.add(Component.literal("§7Item: §6" + PixelmonCompat.getHeldItemName(pokemon)));
        lore.add(Component.literal("§7IVs: §f" + PixelmonCompat.getIvSummary(pokemon)));
        lore.add(Component.literal("§7EVs: §f" + PixelmonCompat.getEvSummary(pokemon)));
        List<String> moves = PixelmonCompat.getMoveNames(pokemon);
        if (!moves.isEmpty()) {
            lore.add(Component.literal("§eMoves:"));
            for (String move : moves) {
                lore.add(Component.literal("§7  • §f" + move));
            }
        }

        ItemStack photo = PixelmonCompat.getPhotoItem(pokemon);
        return theme.applyTooltip(photo, Component.literal(name), lore, isLead || stacks > 0);
    }
}
