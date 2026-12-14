package com.rarecandy.pokedraft.gui;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.draft.DraftEngine;
import com.rarecandy.pokedraft.draft.DraftSession;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.draft.DraftedSlot;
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

public final class DraftBoardMenu {

    private static final int[] CAPSULE_SLOTS = {28, 30, 31, 32, 33, 34};
    private static final int[] CREST_SLOTS = {37, 39, 40, 41, 42, 43};
    private static final Map<UUID, SimpleContainer> OPEN_BOARDS = new ConcurrentHashMap<>();

    private DraftBoardMenu() {
    }

    public static void open(ServerPlayer player) {
        DraftSession session = DraftEngine.getSession(player.getUUID());
        if (session == null) {
            return;
        }

        UUID uuid = player.getUUID();
        SimpleContainer container = new SimpleContainer(54);
        OPEN_BOARDS.put(uuid, container);
        render(container, session);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.draftBoard.resolve(theme.useResourcePack),
                (slotId, clickType) -> handleClick(player, slotId),
                manual -> {
                    OPEN_BOARDS.remove(uuid);
                    if (manual) {
                        TournamentManager.notifyManualDraftClose(player);
                    }
                }
        );
    }

    public static void refreshAllOpen() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        for (Map.Entry<UUID, SimpleContainer> entry : OPEN_BOARDS.entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            DraftSession session = DraftEngine.getSession(entry.getKey());
            if (player != null && session != null) {
                render(entry.getValue(), session);
                SafeContainerMenu.refresh(player);
            } else {
                OPEN_BOARDS.remove(entry.getKey());
            }
        }
    }

    public static void remove(UUID uuid) {
        OPEN_BOARDS.remove(uuid);
    }

    private static void render(SimpleContainer container, DraftSession session) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        ItemStack bg = theme.buildFiller();
        for (int i = 0; i < 54; i++) {
            container.setItem(i, bg.copy());
        }

        container.setItem(2, theme.buildIcon(
                theme.prizePool,
                Component.literal("§e§lPrize Pool: " + ConfigManager.formatCurrency(TournamentManager.currentPot)),
                List.of(
                        Component.literal("§61st: §a" + (int) ConfigManager.firstPlaceCut + "%"),
                        Component.literal("§f2nd: §a" + (int) ConfigManager.secondPlaceCut + "%"),
                        Component.literal("§c3rd: §a" + (int) ConfigManager.thirdPlaceCut + "%")
                ),
                false,
                true
        ));

        int secondsLeft = Math.max(0, session.getRemainingTicks() / 20);
        container.setItem(4, theme.buildIcon(
                theme.statusClock,
                Component.literal("§b§lDraft Timer: §f" + TournamentManager.formatTimer(secondsLeft)),
                List.of(Component.literal("§7Auto-draft triggers when timer hits 00:00.")),
                false,
                true
        ));

        Map<UUID, DraftSession> allSessions = DraftEngine.getActiveSessions();
        int finishedCount = 0;
        for (DraftSession s : allSessions.values()) {
            if (s.isCompleted()) {
                finishedCount++;
            }
        }
        container.setItem(6, theme.buildIcon(
                theme.playersDrafting,
                Component.literal("§a§lPlayers Drafting"),
                List.of(
                        Component.literal("§7Completed: §e" + finishedCount + " / " + allSessions.size()),
                        Component.literal("§7Your Progress: §b" + Math.min(6, session.getCurrentSlot()) + " / 6")
                ),
                false,
                true
        ));

        if (!theme.useResourcePack) {
            container.setItem(19, theme.buildIcon(
                    theme.leadCrown,
                    Component.literal("§6★ Captain Slot"),
                    List.of(Component.literal("§7High-BST Captain Pack below.")),
                    true,
                    false
            ));
        }

        DraftedSlot[] roster = session.getRoster();
        for (int s = 0; s < 6; s++) {
            boolean isCaptain = s == 0;
            int capsuleSlot = CAPSULE_SLOTS[s];
            int crestSlot = CREST_SLOTS[s];
            DraftedSlot drafted = roster[s];

            container.setItem(capsuleSlot, buildRosterSlotIcon(theme, drafted, s, session.getCurrentSlot(), isCaptain));

            if (drafted != null) {
                DraftTier eff = drafted.getEffectiveTier();
                int stacks = drafted.getChemistryStacks();
                String tierColor = GuiThemeConfig.tierLegacyColor(eff);
                String name = tierColor + "§l" + GuiThemeConfig.tierDisplayName(eff)
                        + (stacks > 0 ? " §3▲ +" + stacks + " CHEM" : "");
                List<Component> crestLore = new ArrayList<>();
                crestLore.add(Component.literal("§7Base Tier: " + GuiThemeConfig.tierLegacyColor(drafted.getBaseTier()) + GuiThemeConfig.tierDisplayName(drafted.getBaseTier())));
                crestLore.add(Component.literal("§7Effective Tier: " + tierColor + GuiThemeConfig.tierDisplayName(eff)));
                if (stacks > 0) {
                    crestLore.add(Component.literal("§3Active Synergies:"));
                    for (String syn : drafted.getActiveSynergies()) {
                        crestLore.add(Component.literal("§7- §b" + syn));
                    }
                } else {
                    crestLore.add(Component.literal("§7No active chemistry boosts yet."));
                }
                boolean glint = stacks > 0 || eff == DraftTier.APEX;
                container.setItem(crestSlot, theme.buildIcon(theme.getTierIcon(eff), Component.literal(name), crestLore, glint, false));
            } else {
                container.setItem(crestSlot, theme.useResourcePack
                        ? ItemStack.EMPTY
                        : theme.buildIcon(
                        theme.emptyRosterSlot,
                        Component.literal("§8Slot " + (s + 1) + " Crest"),
                        List.of(Component.literal("§7Draft Slot " + (s + 1) + " to reveal tier.")),
                        false,
                        false
                ));
            }
        }

        ItemStack chemCore = buildChemistryCoreIcon(theme, roster, session.isCompleted());
        for (int slot = 45; slot <= 47; slot++) {
            container.setItem(slot, theme.buildIcon(
                    theme.chemistryBoostCrest,
                    Component.literal("§3§lTeam Chemistry Info"),
                    buildChemistryLore(roster),
                    false,
                    true
            ));
        }

        container.setItem(49, chemCore);

        ItemStack actionStack;
        if (session.isCompleted()) {
            actionStack = theme.buildIcon(
                    theme.lockTeamReady,
                    Component.literal("§a§lTeam Locked & Ready"),
                    List.of(
                            Component.literal("§7Your 6-Pokemon squad is complete!"),
                            Component.literal("§7Waiting for other players to finish...")
                    ),
                    true,
                    true
            );
        } else {
            actionStack = theme.buildIcon(
                    theme.lockTeamWaiting,
                    Component.literal("§e§lOpen Pack #" + (session.getCurrentSlot() + 1) + " (" + session.getCurrentSlot() + "/6)"),
                    List.of(
                            Component.literal("§7Click to open Pack #" + (session.getCurrentSlot() + 1) + ".")
                    ),
                    false,
                    true
            );
        }
        for (int slot = 51; slot <= 53; slot++) {
            container.setItem(slot, actionStack.copy());
        }
    }

    private static ItemStack buildRosterSlotIcon(
            GuiThemeConfig theme,
            DraftedSlot drafted,
            int slotIndex,
            int activeSlot,
            boolean isCaptain
    ) {
        if (drafted != null && drafted.getPokemon() != null) {
            Pokemon pokemon = drafted.getPokemon();
            DraftTier eff = drafted.getEffectiveTier();
            String color = GuiThemeConfig.tierLegacyColor(eff);
            String title = (isCaptain ? "§6★ " : "") + color + "[" + GuiThemeConfig.tierDisplayName(eff) + "] §f"
                    + drafted.getSpecies().getName() + " §7(Gen " + drafted.getGeneration() + ")";
            List<Component> lore = buildDraftedPokemonLore(drafted, pokemon);
            ItemStack sprite = PixelmonCompat.getPhotoItem(pokemon);
            return theme.applyTooltip(sprite, Component.literal(title), lore, drafted.getChemistryStacks() > 0);
        }

        if (slotIndex == activeSlot) {
            GuiThemeConfig.IconSpec spec = isCaptain ? theme.captainCapsule : theme.activeStandardCapsule;
            String title = isCaptain ? "§6§lOpen Captain Pack (1/6)" : "§a§lOpen Standard Pack (" + (slotIndex + 1) + "/6)";
            List<Component> lore = List.of(
                    Component.literal(isCaptain ? "§7High-BST Captain pool!" : "§7Standard draft pool."),
                    Component.literal("§eClick to rip open 3 choices!")
            );
            return theme.buildIcon(spec, Component.literal(title), lore, true, false);
        }

        return theme.buildIcon(
                theme.lockedCapsule,
                Component.literal("§8Locked Slot " + (slotIndex + 1) + "/6"),
                List.of(Component.literal("§7Complete Slot " + (activeSlot + 1) + " first.")),
                false,
                false
        );
    }

    private static List<Component> buildChemistryLore(DraftedSlot[] roster) {
        Set<String> allSynergies = new LinkedHashSet<>();
        int boostedSlots = 0;
        for (DraftedSlot slot : roster) {
            if (slot != null && slot.getChemistryStacks() > 0) {
                boostedSlots++;
                allSynergies.addAll(slot.getActiveSynergies());
            }
        }

        List<Component> lore = new ArrayList<>();
        if (allSynergies.isEmpty()) {
            lore.add(Component.literal("§7No active synergies yet."));
            lore.add(Component.literal("§7Draft matching §bTypes §7or §aGenerations"));
            lore.add(Component.literal("§7to upgrade Pokemon tiers up to §6Apex§7!"));
        } else {
            lore.add(Component.literal("§7Boosted Roster Slots: §b" + boostedSlots + " / 6"));
            lore.add(Component.literal("§3Active Team Synergies:"));
            for (String syn : allSynergies) {
                lore.add(Component.literal("§7- §b" + syn));
            }
        }
        return lore;
    }

    private static ItemStack buildChemistryCoreIcon(GuiThemeConfig theme, DraftedSlot[] roster, boolean completed) {
        List<Component> lore = buildChemistryLore(roster);
        if (completed) {
            lore.add(Component.literal(" "));
            lore.add(Component.literal("§aTeam locked! Waiting for bracket start."));
            return theme.buildIcon(theme.lockTeamReady, Component.literal("§a§lTeam Locked (6/6)"), lore, true, false);
        }
        return theme.buildIcon(
                theme.chemistryCore,
                Component.literal("§3§lChemistry Core"),
                lore,
                lore.size() > 3,
                false
        );
    }

    public static List<Component> buildDraftedPokemonLore(DraftedSlot drafted, Pokemon pokemon) {
        List<Component> lore = new ArrayList<>();
        lore.add(Component.literal("§7Types: §f" + String.join(" / ", drafted.getTypes())));
        lore.add(Component.literal("§7Base Tier: " + GuiThemeConfig.tierLegacyColor(drafted.getBaseTier()) + GuiThemeConfig.tierDisplayName(drafted.getBaseTier())
                + (drafted.getChemistryStacks() > 0 ? " §3(▲ +" + drafted.getChemistryStacks() + " CHEM)" : "")));
        if (!drafted.getActiveSynergies().isEmpty()) {
            lore.add(Component.literal("§3Synergies: §b" + String.join(", ", drafted.getActiveSynergies())));
        }
        lore.add(Component.literal(" "));
        lore.add(Component.literal("§7Ability: §b" + PixelmonCompat.getAbilityName(pokemon)));
        lore.add(Component.literal("§7Nature: §b" + PixelmonCompat.getNatureName(pokemon)));
        lore.add(Component.literal("§7Held Item: §b" + PixelmonCompat.getHeldItemName(pokemon)));
        lore.add(Component.literal("§7IVs: §f" + PixelmonCompat.getIvSummary(pokemon)));
        lore.add(Component.literal("§7EVs: §f" + PixelmonCompat.getEvSummary(pokemon)));
        lore.add(Component.literal(" "));
        lore.add(Component.literal("§eMoves:"));
        for (String move : PixelmonCompat.getMoveNames(pokemon)) {
            lore.add(Component.literal("§7- §a" + move));
        }
        return lore;
    }

    private static void handleClick(ServerPlayer player, int slotId) {
        DraftSession session = DraftEngine.getSession(player.getUUID());
        if (session == null || session.isCompleted()) {
            return;
        }

        int targetDraftSlot = -1;
        for (int i = 0; i < CAPSULE_SLOTS.length; i++) {
            if (CAPSULE_SLOTS[i] == slotId) {
                targetDraftSlot = i;
                break;
            }
        }
        if (slotId >= 51 && slotId <= 53) {
            targetDraftSlot = session.getCurrentSlot();
        }

        if (targetDraftSlot == session.getCurrentSlot()) {
            player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.MASTER, 0.8F, 1.1F);
            UUID uuid = player.getUUID();
            OPEN_BOARDS.remove(uuid);
            SafeContainerMenu.markInternalTransition(uuid);
            if (!session.getCurrentChoices().isEmpty()) {
                PackOpeningMenu.open(player);
            } else {
                PackOpeningMenu.open(player);
            }
        }
    }
}
