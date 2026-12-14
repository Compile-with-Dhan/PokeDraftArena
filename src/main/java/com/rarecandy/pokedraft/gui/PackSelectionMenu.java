package com.rarecandy.pokedraft.gui;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.draft.ChemistryEngine;
import com.rarecandy.pokedraft.draft.ChemistryImpact;
import com.rarecandy.pokedraft.draft.DraftEngine;
import com.rarecandy.pokedraft.draft.DraftOption;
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

public final class PackSelectionMenu {

    private static final int[] CREST_SLOTS = {10, 13, 16};
    private static final int[] SPRITE_SLOTS = {19, 22, 25};
    private static final int[] SELECT_SLOTS = {28, 31, 34};
    private static final int[] ROSTER_STRIP_SLOTS = {46, 47, 48, 50, 51, 52};

    private static final Map<UUID, SimpleContainer> OPEN_PACKS = new ConcurrentHashMap<>();

    private PackSelectionMenu() {
    }

    public static void open(ServerPlayer player) {
        DraftSession session = DraftEngine.getSession(player.getUUID());
        boolean isReroll = session != null && session.isRerollActive();
        if (session == null || (session.isCompleted() && !isReroll)) {
            DraftBoardMenu.open(player);
            return;
        }

        UUID uuid = player.getUUID();
        SimpleContainer container = new SimpleContainer(54);
        OPEN_PACKS.put(uuid, container);
        render(player, container, session);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.packSelection.resolve(theme.useResourcePack),
                (slotId, clickType) -> handleClick(player, slotId),
                manual -> {
                    OPEN_PACKS.remove(uuid);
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
    }

    public static void refreshAllOpen() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        for (Map.Entry<UUID, SimpleContainer> entry : OPEN_PACKS.entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            DraftSession session = DraftEngine.getSession(entry.getKey());
            if (player != null && session != null && (!session.isCompleted() || session.isRerollActive())) {
                render(player, entry.getValue(), session);
                SafeContainerMenu.refresh(player);
            } else {
                OPEN_PACKS.remove(entry.getKey());
            }
        }
    }

    public static void remove(UUID uuid) {
        OPEN_PACKS.remove(uuid);
    }

    private static void render(ServerPlayer player, SimpleContainer container, DraftSession session) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        ItemStack bg = theme.buildFiller();
        for (int i = 0; i < 54; i++) {
            container.setItem(i, bg.copy());
        }

        boolean isReroll = session.isRerollActive();
        boolean isCaptain = !isReroll && session.getCurrentSlot() == 0;
        int packNum = (isReroll ? session.getActiveRerollTargetSlot() : session.getCurrentSlot()) + 1;
        String packLabel = isReroll
                ? "§b§lTactical Reroll (Slot " + packNum + "/6)"
                : (isCaptain ? "§6§lCaptain Pack (1/6)" : "§b§lStandard Pack (" + packNum + "/6)");
        container.setItem(0, theme.buildIcon(
                isCaptain ? theme.captainCapsule : theme.activeStandardCapsule,
                Component.literal(packLabel),
                List.of(Component.literal(isReroll
                        ? "§7Pick 1 replacement Pokemon for Slot #" + packNum + "."
                        : "§7Pick 1 Pokemon to add to your squad.")),
                isCaptain || isReroll,
                false
        ));

        int secondsLeft = Math.max(0, session.getRemainingTicks() / 20);
        container.setItem(4, theme.buildIcon(
                theme.statusClock,
                Component.literal(isReroll
                        ? "§b§lReroll Choice"
                        : "§b§lPick Countdown: §f" + TournamentManager.formatTimer(secondsLeft)),
                List.of(Component.literal(isReroll
                        ? "§7Close menu to keep your previous Pokemon."
                        : "§7Auto-picks strongest synergy if timer expires.")),
                false,
                true
        ));

        List<DraftOption> choices = DraftEngine.openPack(player.getUUID());
        DraftedSlot[] roster = session.getRoster();

        for (int col = 0; col < 3 && col < choices.size(); col++) {
            DraftOption option = choices.get(col);
            ChemistryImpact impact = ChemistryEngine.simulatePick(session, option);
            DraftTier baseTier = option.getBaseTier();
            DraftTier effectiveTier = impact.getCandidateEffectiveTier();
            boolean selfBoosted = effectiveTier.getLevel() > baseTier.getLevel();
            boolean hasAnyBoost = selfBoosted || !impact.getTeammateUpgrades().isEmpty();

            String effColor = GuiThemeConfig.tierLegacyColor(effectiveTier);
            String crestTitle = effColor + "§l" + GuiThemeConfig.tierDisplayName(effectiveTier)
                    + (selfBoosted ? " §b▲ Boosts to " + GuiThemeConfig.tierDisplayName(effectiveTier) + "!" : "");
            List<Component> crestLore = new ArrayList<>();
            crestLore.add(Component.literal("§7Base Tier: " + GuiThemeConfig.tierLegacyColor(baseTier) + GuiThemeConfig.tierDisplayName(baseTier)));
            crestLore.add(Component.literal("§7Projected Tier: " + effColor + GuiThemeConfig.tierDisplayName(effectiveTier)));
            if (!impact.getCandidateSynergies().isEmpty()) {
                crestLore.add(Component.literal("§3Self Synergies: §b" + String.join(", ", impact.getCandidateSynergies())));
            }
            if (!impact.getTeammateUpgrades().isEmpty()) {
                crestLore.add(Component.literal("§aTeammate Upgrades: §e+" + impact.getTeammateUpgrades().size()));
            }
            container.setItem(CREST_SLOTS[col], theme.buildIcon(
                    selfBoosted ? theme.chemistryBoostCrest : theme.getTierIcon(effectiveTier),
                    Component.literal(crestTitle),
                    crestLore,
                    hasAnyBoost || effectiveTier == DraftTier.APEX,
                    false
            ));

            Pokemon preview = option.getPreviewPokemon();
            String spriteTitle = effColor + "[" + GuiThemeConfig.tierDisplayName(effectiveTier) + "] §f"
                    + option.getSpeciesName() + " §7(Gen " + option.getGeneration() + ")";
            List<Component> spriteLore = buildOptionLore(option, impact, roster);
            ItemStack sprite = PixelmonCompat.getPhotoItem(preview);
            container.setItem(SPRITE_SLOTS[col], theme.applyTooltip(sprite, Component.literal(spriteTitle), spriteLore, hasAnyBoost));

            GuiThemeConfig.IconSpec selectSpec = hasAnyBoost
                    ? theme.lockTeamReady
                    : theme.getTierGlassPaneSpec(baseTier);
            String selectTitle = hasAnyBoost
                    ? "§a§lSelect " + option.getSpeciesName() + " §3(▲ CHEM BOOST)"
                    : "§e§lSelect " + option.getSpeciesName();
            List<Component> selectLore = new ArrayList<>();
            selectLore.add(Component.literal("§7Click to draft into Slot " + packNum + "/6."));
            if (hasAnyBoost) {
                selectLore.add(Component.literal("§bTriggers Chemistry Boost!"));
            }
            container.setItem(SELECT_SLOTS[col], theme.buildIcon(selectSpec, Component.literal(selectTitle), selectLore, hasAnyBoost, true));
        }

        for (int slot = 36; slot <= 44; slot++) {
            container.setItem(slot, theme.useResourcePack ? ItemStack.EMPTY : bg.copy());
        }

        Set<String> activeSynergies = new LinkedHashSet<>();
        for (int i = 0; i < 6; i++) {
            int targetSlot = ROSTER_STRIP_SLOTS[i];
            DraftedSlot drafted = roster[i];
            if (drafted != null && drafted.getPokemon() != null) {
                activeSynergies.addAll(drafted.getActiveSynergies());
                DraftTier eff = drafted.getEffectiveTier();
                String title = GuiThemeConfig.tierLegacyColor(eff) + "[" + GuiThemeConfig.tierDisplayName(eff) + "] §f" + drafted.getSpecies().getName();
                ItemStack icon = PixelmonCompat.getPhotoItem(drafted.getPokemon());
                container.setItem(targetSlot, theme.applyTooltip(
                        icon,
                        Component.literal(title),
                        DraftBoardMenu.buildDraftedPokemonLore(drafted, drafted.getPokemon()),
                        drafted.getChemistryStacks() > 0
                ));
            } else {
                container.setItem(targetSlot, theme.useResourcePack
                        ? ItemStack.EMPTY
                        : theme.buildIcon(
                        theme.emptyRosterSlot,
                        Component.literal("§8Slot " + (i + 1) + " Empty"),
                        List.of(),
                        false,
                        false
                ));
            }
        }

        List<Component> coreLore = new ArrayList<>();
        if (activeSynergies.isEmpty()) {
            coreLore.add(Component.literal("§7No active team synergies yet."));
        } else {
            coreLore.add(Component.literal("§3Active Synergies:"));
            for (String syn : activeSynergies) {
                coreLore.add(Component.literal("§7- §b" + syn));
            }
        }
        container.setItem(49, theme.buildIcon(
                theme.chemistryCore,
                Component.literal("§3§lRoster Chemistry"),
                coreLore,
                !activeSynergies.isEmpty(),
                false
        ));
    }

    private static List<Component> buildOptionLore(DraftOption option, ChemistryImpact impact, DraftedSlot[] roster) {
        Pokemon pokemon = option.getPreviewPokemon();
        List<Component> lore = new ArrayList<>();
        lore.add(Component.literal("§7Types: §f" + String.join(" / ", option.getTypes())));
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
        lore.add(Component.literal(" "));
        lore.add(Component.literal("§3Chemistry Impact:"));

        boolean hasImpact = false;
        if (impact.getCandidateEffectiveTier().getLevel() > option.getBaseTier().getLevel()) {
            hasImpact = true;
            lore.add(Component.literal("§b- Self: " + GuiThemeConfig.tierDisplayName(option.getBaseTier())
                    + " -> " + GuiThemeConfig.tierLegacyColor(impact.getCandidateEffectiveTier())
                    + GuiThemeConfig.tierDisplayName(impact.getCandidateEffectiveTier())));
        }
        for (String syn : impact.getCandidateSynergies()) {
            hasImpact = true;
            lore.add(Component.literal("§7- Synergy: §b" + syn));
        }
        for (Map.Entry<Integer, DraftTier> upgrade : impact.getTeammateUpgrades().entrySet()) {
            hasImpact = true;
            DraftedSlot mate = roster[upgrade.getKey()];
            String mateName = mate != null && mate.getSpecies() != null ? mate.getSpecies().getName() : "Slot " + (upgrade.getKey() + 1);
            lore.add(Component.literal("§a- Teammate #" + (upgrade.getKey() + 1) + " (" + mateName + "): -> "
                    + GuiThemeConfig.tierLegacyColor(upgrade.getValue()) + GuiThemeConfig.tierDisplayName(upgrade.getValue())));
        }
        if (!hasImpact) {
            lore.add(Component.literal("§8- None"));
        }
        return lore;
    }

    private static void handleClick(ServerPlayer player, int slotId) {
        int choiceIndex = -1;
        for (int i = 0; i < 3; i++) {
            if (slotId == SPRITE_SLOTS[i] || slotId == SELECT_SLOTS[i]) {
                choiceIndex = i;
                break;
            }
        }
        if (choiceIndex < 0) {
            return;
        }

        UUID uuid = player.getUUID();
        DraftSession preSession = DraftEngine.getSession(uuid);
        boolean wasReroll = preSession != null && preSession.isRerollActive();
        if (DraftEngine.selectOption(uuid, choiceIndex)) {
            OPEN_PACKS.remove(uuid);
            DraftSession session = DraftEngine.getSession(uuid);
            if (wasReroll) {
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.MASTER, 0.9F, 1.25F);
                SafeContainerMenu.markInternalTransition(uuid);
                TacticalTeamMenu.open(player);
                return;
            }
            if (session != null && session.isCompleted()) {
                player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1.0F, 1.0F);
                TournamentManager.removeDraftConsoleItem(player);
            } else {
                player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.MASTER, 0.9F, 1.2F);
            }
            SafeContainerMenu.markInternalTransition(uuid);
            DraftBoardMenu.open(player);
        }
    }
}
