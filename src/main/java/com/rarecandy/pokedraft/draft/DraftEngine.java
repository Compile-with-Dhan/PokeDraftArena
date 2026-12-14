package com.rarecandy.pokedraft.draft;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.pokemon.species.Species;
import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.LoadoutRepository;
import com.rarecandy.pokedraft.db.DatabaseManager;
import com.rarecandy.pokedraft.model.PlayerData;
import com.rarecandy.pokedraft.util.ServerTaskScheduler;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class DraftEngine {

    private static final Map<UUID, DraftSession> ACTIVE_SESSIONS = new LinkedHashMap<>();
    private static final Map<UUID, PlayerData> SESSION_PLAYER_DATA = new LinkedHashMap<>();
    private static ServerTaskScheduler.ScheduledTask timeoutTask;
    private static Runnable onAllCompletedCallback;
    private static boolean completionDispatched = false;

    private static final DraftBuildService BUILD_SERVICE = new DraftBuildService() {
        @Override
        public Pokemon build(Species species, DraftTier tier, boolean shiny) {
            return buildPokemon(species, tier, shiny);
        }

        @Override
        public Pokemon build(Species species, DraftTier tier, LoadoutRepository.LoadoutEntry customLoadout, boolean shiny) {
            return buildPokemon(species, tier, customLoadout, shiny);
        }
    };

    private DraftEngine() {
    }

    public static Pokemon buildPokemon(Species species, DraftTier tier, boolean shiny) {
        String mode = ConfigManager.normalizeDraftPoolMode(ConfigManager.draftPoolMode);
        ConfigManager.PokemonLoadout loadout = "default_only".equals(mode)
                ? null
                : ConfigManager.getLoadout(tier, species != null ? species.getName() : null);
        TierPreset preset = ConfigManager.getTierPreset(tier);
        return PixelmonCompat.buildCompetitivePokemon(species, tier, loadout, preset, shiny);
    }

    public static Pokemon buildPokemon(
            Species species,
            DraftTier tier,
            LoadoutRepository.LoadoutEntry customLoadout,
            boolean shiny
    ) {
        String mode = ConfigManager.normalizeDraftPoolMode(ConfigManager.draftPoolMode);
        ConfigManager.PokemonLoadout loadout = "default_only".equals(mode) ? null : customLoadout;
        TierPreset preset = ConfigManager.getTierPreset(tier);
        return PixelmonCompat.buildCompetitivePokemon(species, tier, loadout, preset, shiny);
    }

    public static void startDraft(Collection<PlayerData> players, Runnable onAllCompleted) {
        clearAll();
        onAllCompletedCallback = onAllCompleted;
        completionDispatched = false;

        if (players == null || players.isEmpty()) {
            dispatchCompletionIfReady();
            return;
        }

        int initialTicks = Math.max(20, ConfigManager.draftTimeoutSeconds * 20);
        for (PlayerData data : players) {
            if (data == null || data.getPlayerUUID() == null) {
                continue;
            }
            UUID uuid = data.getPlayerUUID();
            DraftSession session = new DraftSession(uuid, initialTicks);
            ACTIVE_SESSIONS.put(uuid, session);
            SESSION_PLAYER_DATA.put(uuid, data);
            openPack(uuid);
        }

        timeoutTask = ServerTaskScheduler.scheduleRepeating(20, 20, task -> {
            if (ACTIVE_SESSIONS.isEmpty()) {
                task.cancel();
                timeoutTask = null;
                return;
            }

            List<UUID> timedOut = new ArrayList<>();
            for (DraftSession session : ACTIVE_SESSIONS.values()) {
                if (session.isCompleted()) {
                    continue;
                }
                int nextTicks = Math.max(0, session.getRemainingTicks() - 20);
                session.setRemainingTicks(nextTicks);
                if (nextTicks <= 0) {
                    timedOut.add(session.getPlayerId());
                }
            }

            if (!timedOut.isEmpty()) {
                for (DraftSession session : new ArrayList<>(ACTIVE_SESSIONS.values())) {
                    if (!session.isCompleted()) {
                        autoCompleteRemaining(session.getPlayerId());
                    }
                }
            }

            if (areAllSessionsCompleted()) {
                task.cancel();
                timeoutTask = null;
                dispatchCompletionIfReady();
            }
        });
    }

    public static List<DraftOption> openPack(UUID playerId) {
        DraftSession session = ACTIVE_SESSIONS.get(playerId);
        if (session == null || (session.isCompleted() && !session.isRerollActive())) {
            return List.of();
        }
        if (session.getCurrentChoices().isEmpty()) {
            boolean isCaptain = !session.isRerollActive() && session.getCurrentSlot() == 0;
            List<DraftOption> rolled = DraftPoolManager.rollPack(session, isCaptain, BUILD_SERVICE);
            session.setCurrentChoices(rolled);
        }
        return List.copyOf(session.getCurrentChoices());
    }

    public static boolean selectOption(UUID playerId, int choiceIndex) {
        DraftSession session = ACTIVE_SESSIONS.get(playerId);
        if (session == null) {
            return false;
        }
        if (session.isRerollActive()) {
            return completeSlotReroll(session, choiceIndex);
        }
        if (session.isCompleted()) {
            return false;
        }

        List<DraftOption> choices = openPack(playerId);
        if (choiceIndex < 0 || choiceIndex >= choices.size()) {
            return false;
        }

        int slotIndex = session.getCurrentSlot();
        if (slotIndex < 0 || slotIndex >= 6) {
            return false;
        }

        DraftOption chosen = choices.get(choiceIndex);
        boolean isCaptain = slotIndex == 0;
        Pokemon initialPokemon = chosen.getPreviewPokemon() != null
                ? chosen.getPreviewPokemon()
                : BUILD_SERVICE.build(chosen.getSpecies(), chosen.getBaseTier(), chosen.getCustomLoadout(), false);

        DraftedSlot drafted = new DraftedSlot(
                slotIndex,
                isCaptain,
                chosen.getSpecies(),
                chosen.getBaseTier(),
                chosen.getBaseTier(),
                0,
                List.of(),
                chosen.getTypes(),
                chosen.getGeneration(),
                initialPokemon,
                chosen.getCustomLoadout()
        );

        session.getRoster()[slotIndex] = drafted;
        session.setCurrentChoices(List.of());

        ChemistryEngine.recalculateRoster(session, BUILD_SERVICE);

        int nextSlot = slotIndex + 1;
        session.setCurrentSlot(nextSlot);

        if (nextSlot >= 6) {
            session.setCompleted(true);
            syncSessionToPlayerData(session);
            dispatchCompletionIfReady();
        } else {
            openPack(playerId);
        }

        return true;
    }

    public static boolean setLeadSlot(UUID playerId, int slotIndex) {
        DraftSession session = ACTIVE_SESSIONS.get(playerId);
        if (session == null || slotIndex < 0 || slotIndex >= 6) {
            return false;
        }
        session.setLeadSlot(slotIndex);
        if (session.isCompleted()) {
            syncSessionToPlayerData(session);
        }
        return true;
    }

    public static void normalizeLeadToZero(DraftSession session) {
        if (session == null || !session.isCompleted()) {
            return;
        }
        int lead = session.getLeadSlot();
        if (lead > 0 && lead < 6) {
            DraftedSlot[] roster = session.getRoster();
            DraftedSlot tmp = roster[0];
            roster[0] = roster[lead];
            roster[lead] = tmp;
            session.setLeadSlot(0);
            syncSessionToPlayerData(session);
        }
    }

    public static boolean swapRosterSlots(UUID playerId, int slotA, int slotB) {
        DraftSession session = ACTIVE_SESSIONS.get(playerId);
        if (session == null || !session.isCompleted() || slotA < 0 || slotA >= 6 || slotB < 0 || slotB >= 6 || slotA == slotB) {
            return false;
        }
        normalizeLeadToZero(session);
        DraftedSlot[] roster = session.getRoster();
        DraftedSlot tmp = roster[slotA];
        roster[slotA] = roster[slotB];
        roster[slotB] = tmp;
        session.setLeadSlot(0);
        syncSessionToPlayerData(session);
        return true;
    }

    public static boolean startSlotReroll(UUID playerId, int targetSlot) {
        DraftSession session = ACTIVE_SESSIONS.get(playerId);
        if (session == null || !session.isCompleted() || targetSlot < 0 || targetSlot >= 6) {
            return false;
        }
        normalizeLeadToZero(session);
        DraftedSlot existing = session.getRoster()[targetSlot];
        if (existing == null || existing.isCaptain()) {
            return false;
        }
        List<DraftOption> choices = DraftPoolManager.rollPack(session, false, BUILD_SERVICE);
        if (choices.isEmpty()) {
            return false;
        }
        session.setActiveRerollTargetSlot(targetSlot);
        session.setCurrentChoices(choices);
        return true;
    }

    public static void cancelSlotReroll(UUID playerId) {
        DraftSession session = ACTIVE_SESSIONS.get(playerId);
        if (session == null || !session.isRerollActive()) {
            return;
        }
        session.setActiveRerollTargetSlot(-1);
        session.setCurrentChoices(List.of());
    }

    private static boolean completeSlotReroll(DraftSession session, int choiceIndex) {
        int targetSlot = session.getActiveRerollTargetSlot();
        if (targetSlot < 0 || targetSlot >= 6) {
            return false;
        }
        List<DraftOption> choices = List.copyOf(session.getCurrentChoices());
        if (choiceIndex < 0 || choiceIndex >= choices.size()) {
            return false;
        }
        DraftOption chosen = choices.get(choiceIndex);
        Pokemon initialPokemon = chosen.getPreviewPokemon() != null
                ? chosen.getPreviewPokemon()
                : BUILD_SERVICE.build(chosen.getSpecies(), chosen.getBaseTier(), chosen.getCustomLoadout(), false);
        DraftedSlot replaced = new DraftedSlot(
                targetSlot,
                false,
                chosen.getSpecies(),
                chosen.getBaseTier(),
                chosen.getBaseTier(),
                0,
                List.of(),
                chosen.getTypes(),
                chosen.getGeneration(),
                initialPokemon,
                chosen.getCustomLoadout()
        );
        session.getRoster()[targetSlot] = replaced;
        session.setActiveRerollTargetSlot(-1);
        session.setCurrentChoices(List.of());
        ChemistryEngine.recalculateRoster(session, BUILD_SERVICE);
        syncSessionToPlayerData(session);
        return true;
    }

    public static void autoCompleteRemaining(UUID playerId) {
        DraftSession session = ACTIVE_SESSIONS.get(playerId);
        if (session == null || session.isCompleted()) {
            return;
        }

        while (!session.isCompleted() && session.getCurrentSlot() < 6) {
            List<DraftOption> choices = openPack(playerId);
            if (choices.isEmpty()) {
                break;
            }

            int bestIndex = 0;
            int bestScore = Integer.MIN_VALUE;
            for (int i = 0; i < choices.size(); i++) {
                DraftOption option = choices.get(i);
                ChemistryImpact impact = ChemistryEngine.simulatePick(session, option);
                int score = impact.getCandidateEffectiveTier().getLevel() * 10
                        + impact.getTeammateUpgrades().size() * 5
                        + impact.getCandidateSynergies().size();
                if (score > bestScore) {
                    bestScore = score;
                    bestIndex = i;
                }
            }

            if (!selectOption(playerId, bestIndex)) {
                break;
            }
        }
    }

    public static DraftSession getSession(UUID playerId) {
        return ACTIVE_SESSIONS.get(playerId);
    }

    public static boolean forfeitSession(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        DraftSession removed = ACTIVE_SESSIONS.remove(playerId);
        SESSION_PLAYER_DATA.remove(playerId);
        if (removed == null) {
            return false;
        }
        if (ACTIVE_SESSIONS.isEmpty()) {
            if (timeoutTask != null) {
                timeoutTask.cancel();
                timeoutTask = null;
            }
            return true;
        }
        dispatchCompletionIfReady();
        return true;
    }

    public static Map<UUID, DraftSession> getActiveSessions() {
        return Map.copyOf(ACTIVE_SESSIONS);
    }

    public static void clearAll() {
        if (timeoutTask != null) {
            timeoutTask.cancel();
            timeoutTask = null;
        }
        ACTIVE_SESSIONS.clear();
        SESSION_PLAYER_DATA.clear();
        onAllCompletedCallback = null;
        completionDispatched = false;
    }

    private static void syncSessionToPlayerData(DraftSession session) {
        PlayerData data = SESSION_PLAYER_DATA.get(session.getPlayerId());
        if (data == null) {
            return;
        }

        data.getLockedPokemon().clear();
        DraftedSlot[] roster = session.getRoster();
        int lead = Math.max(0, Math.min(5, session.getLeadSlot()));
        int outSlot = 0;

        if (roster[lead] != null && roster[lead].getPokemon() != null) {
            data.getLockedPokemon().put(outSlot++, roster[lead].getPokemon());
        }
        for (int i = 0; i < roster.length; i++) {
            if (i == lead) {
                continue;
            }
            if (roster[i] != null && roster[i].getPokemon() != null) {
                data.getLockedPokemon().put(outSlot++, roster[i].getPokemon());
            }
        }

        Map<Integer, Pokemon> snapshot = new LinkedHashMap<>(data.getLockedPokemon());
        CompletableFuture.runAsync(() ->
                DatabaseManager.savePlayerPokemon(data.getPlayerUUID(), data.getBetTier(), snapshot));
    }

    private static boolean areAllSessionsCompleted() {
        if (ACTIVE_SESSIONS.isEmpty()) {
            return false;
        }
        for (DraftSession session : ACTIVE_SESSIONS.values()) {
            if (!session.isCompleted()) {
                return false;
            }
        }
        return true;
    }

    private static void dispatchCompletionIfReady() {
        if (completionDispatched || !areAllSessionsCompleted()) {
            return;
        }
        completionDispatched = true;
        if (timeoutTask != null) {
            timeoutTask.cancel();
            timeoutTask = null;
        }
        if (onAllCompletedCallback != null) {
            Runnable callback = onAllCompletedCallback;
            onAllCompletedCallback = null;
            callback.run();
        }
    }
}
