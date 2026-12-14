package com.rarecandy.pokedraft.compat;

import com.pixelmonmod.api.parsing.ParseAttempt;
import com.pixelmonmod.api.pokemon.PokemonSpecification;
import com.pixelmonmod.api.pokemon.PokemonSpecificationProxy;
import com.pixelmonmod.pixelmon.Pixelmon;
import com.pixelmonmod.pixelmon.api.battles.AttackCategory;
import com.pixelmonmod.pixelmon.api.battles.BattleEndCause;
import com.pixelmonmod.pixelmon.api.battles.BattleType;
import com.pixelmonmod.pixelmon.api.context.ContextKeys;
import com.pixelmonmod.pixelmon.api.economy.BankAccountProxy;
import com.pixelmonmod.pixelmon.api.events.DropEvent;
import com.pixelmonmod.pixelmon.api.events.HeldItemChangedEvent;
import com.pixelmonmod.pixelmon.api.events.PixelmonBlockStartingBattleEvent;
import com.pixelmonmod.pixelmon.api.events.PixelmonTradeEvent;
import com.pixelmonmod.pixelmon.api.events.PokeBallImpactEvent;
import com.pixelmonmod.pixelmon.api.events.PokemonReceivedEvent;
import com.pixelmonmod.pixelmon.api.events.PokemonSendOutEvent;
import com.pixelmonmod.pixelmon.api.events.ThrowPokeballEvent;
import com.pixelmonmod.pixelmon.api.events.battles.AttackEvent;
import com.pixelmonmod.pixelmon.api.events.battles.BagItemEvent;
import com.pixelmonmod.pixelmon.api.events.battles.UseBattleItemEvent;
import com.pixelmonmod.pixelmon.api.pokemon.Nature;
import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.pokemon.PokemonFactory;
import com.pixelmonmod.pixelmon.api.pokemon.ability.Ability;
import com.pixelmonmod.pixelmon.api.pokemon.ability.AbilityRegistry;
import com.pixelmonmod.pixelmon.api.pokemon.species.Species;
import com.pixelmonmod.pixelmon.api.pokemon.species.Stats;
import com.pixelmonmod.pixelmon.api.pokemon.species.abilities.Abilities;
import com.pixelmonmod.pixelmon.api.pokemon.species.moves.Moves;
import com.pixelmonmod.pixelmon.api.pokemon.species.stat.ImmutableBattleStats;
import com.pixelmonmod.pixelmon.api.pokemon.stats.BattleStatsType;
import com.pixelmonmod.pixelmon.api.pokemon.stats.Moveset;
import com.pixelmonmod.pixelmon.api.pokemon.type.Type;
import com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies;
import com.pixelmonmod.pixelmon.api.storage.PlayerPartyStorage;
import com.pixelmonmod.pixelmon.api.storage.StoragePosition;
import com.pixelmonmod.pixelmon.api.storage.StorageProxy;
import com.pixelmonmod.pixelmon.api.util.helpers.SpriteItemHelper;
import com.pixelmonmod.pixelmon.comm.EnumUpdateType;
import com.pixelmonmod.pixelmon.battles.BattleRegistry;
import com.pixelmonmod.pixelmon.battles.api.BattleBuilder;
import com.pixelmonmod.pixelmon.battles.attacks.Attack;
import com.pixelmonmod.pixelmon.battles.attacks.ImmutableAttack;
import com.pixelmonmod.pixelmon.battles.controller.BattleController;
import com.pixelmonmod.pixelmon.battles.controller.participants.BattleParticipant;
import com.pixelmonmod.pixelmon.battles.controller.participants.PixelmonWrapper;
import com.pixelmonmod.pixelmon.battles.controller.participants.PlayerParticipant;
import com.pixelmonmod.pixelmon.blocks.machines.CloningMachineBlock;
import com.pixelmonmod.pixelmon.blocks.machines.HealerBlock;
import com.pixelmonmod.pixelmon.blocks.machines.PCBlock;
import com.pixelmonmod.pixelmon.blocks.machines.TradeMachineBlock;
import com.pixelmonmod.pixelmon.comm.packetHandlers.battles.CloseBattlePacket;
import com.pixelmonmod.pixelmon.comm.packetHandlers.battles.ExitBattlePacket;
import com.pixelmonmod.pixelmon.init.registry.PixelmonRegistry;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.LoadoutRepository;
import com.rarecandy.pokedraft.draft.DraftOption;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.draft.DraftedSlot;
import com.rarecandy.pokedraft.draft.TierPreset;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

public final class PixelmonCompat {

    public enum PreMatchBattleStatus {
        CLEAR,
        ENDED_NON_PVP,
        BLOCKED_PVP
    }

    private static final Random RANDOM = new Random();
    private static final Method POKEMON_SET_LOCKED_METHOD = resolvePokemonSetLockedMethod();
    private static final Method PARTY_SEND_CLIENT_UPDATE_METHOD = resolvePartySendClientUpdateMethod();
    private static final BattleStatsType[] ALL_STATS = {
            BattleStatsType.HP,
            BattleStatsType.ATTACK,
            BattleStatsType.DEFENSE,
            BattleStatsType.SPECIAL_ATTACK,
            BattleStatsType.SPECIAL_DEFENSE,
            BattleStatsType.SPEED
    };

    private PixelmonCompat() {
    }

    private static Method resolvePokemonSetLockedMethod() {
        try {
            return Pokemon.class.getMethod("setLocked", boolean.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method resolvePartySendClientUpdateMethod() {
        try {
            return PlayerPartyStorage.class.getMethod("sendClientUpdatePacket");
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void syncPartyToClient(PlayerPartyStorage party) {
        if (party == null) {
            return;
        }
        party.shouldSendUpdates(true);
        for (int i = 0; i < 6; i++) {
            Pokemon slotMon = party.get(i);
            party.set(i, slotMon);
            party.notifyListeners(new StoragePosition(-1, i), slotMon, EnumUpdateType.CLIENT);
        }
        party.setNeedsSaving();
        if (PARTY_SEND_CLIENT_UPDATE_METHOD != null) {
            try {
                PARTY_SEND_CLIENT_UPDATE_METHOD.invoke(party);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void lockTournamentPokemon(Pokemon pokemon) {
        if (pokemon == null) {
            return;
        }
        if (!pokemon.hasFlag("untradeable")) {
            pokemon.addFlag("untradeable");
        }
        if (!pokemon.hasFlag("unbreedable")) {
            pokemon.addFlag("unbreedable");
        }
        if (!pokemon.hasFlag("pokedraft_temp")) {
            pokemon.addFlag("pokedraft_temp");
        }
        if (POKEMON_SET_LOCKED_METHOD != null) {
            try {
                POKEMON_SET_LOCKED_METHOD.invoke(pokemon, true);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void swapPartyWithTempPokemon(ServerPlayer player, Pokemon[] slots) {
        if (slots != null) {
            for (Pokemon poke : slots) {
                lockTournamentPokemon(poke);
            }
        }
        setPartyFromSlots(player, slots);
    }

    public static PlayerPartyStorage getParty(ServerPlayer player) {
        return StorageProxy.getPartyNow(player);
    }

    public static CompoundTag savePartyNbt(ServerPlayer player, HolderLookup.Provider provider) {
        CompoundTag partyBackup = new CompoundTag();
        PlayerPartyStorage party = getParty(player);
        if (party != null) {
            party.writeToNBT(partyBackup, provider);
        }
        return partyBackup;
    }

    public static void restorePartyNbt(ServerPlayer player, CompoundTag partyNbt, HolderLookup.Provider provider) {
        if (partyNbt == null) {
            return;
        }
        PlayerPartyStorage party = getParty(player);
        if (party != null) {
            for (int i = 0; i < 6; i++) {
                party.set(i, null);
            }
            party.readFromNBT(partyNbt, provider);
            syncPartyToClient(party);
        }
    }

    public static void setPartyFromSlots(ServerPlayer player, Pokemon[] slots) {
        PlayerPartyStorage party = getParty(player);
        if (party != null) {
            party.shouldSendUpdates(true);
            for (int i = 0; i < 6; i++) {
                Pokemon poke = (slots != null && i < slots.length) ? slots[i] : null;
                party.set(i, poke);
            }
            syncPartyToClient(party);
        }
    }

    public static ItemStack getPhotoItem(Pokemon pokemon) {
        return SpriteItemHelper.getPhoto(pokemon);
    }

    public static String getPokemonName(Pokemon pokemon) {
        if (pokemon == null || pokemon.getSpecies() == null) {
            return "Unknown";
        }
        return pokemon.getSpecies().getName();
    }

    public static List<String> getPokemonTypes(Pokemon pokemon) {
        if (pokemon == null) {
            return List.of();
        }
        return getTypeNames(pokemon.getSpecies());
    }

    public static int getPokemonGeneration(Pokemon pokemon) {
        if (pokemon == null) {
            return 0;
        }
        return getGeneration(pokemon.getSpecies());
    }

    public static String getAbilityName(Pokemon pokemon) {
        if (pokemon == null || pokemon.getAbilityName() == null || pokemon.getAbilityName().isEmpty()) {
            return "None";
        }
        return pokemon.getAbilityName();
    }

    public static String getNatureName(Pokemon pokemon) {
        if (pokemon == null || pokemon.getNature() == null) {
            return "Hardy";
        }
        String raw = pokemon.getNature().name();
        return raw.substring(0, 1).toUpperCase(Locale.ROOT) + raw.substring(1).toLowerCase(Locale.ROOT);
    }

    public static String getHeldItemName(Pokemon pokemon) {
        if (pokemon == null || pokemon.getHeldItem().isEmpty()) {
            return "None";
        }
        return pokemon.getHeldItem().getHoverName().getString();
    }

    public static List<String> getMoveNames(Pokemon pokemon) {
        if (pokemon == null || pokemon.getMoveset() == null) {
            return List.of();
        }
        List<String> moves = new ArrayList<>();
        for (Attack attack : pokemon.getMoveset()) {
            if (attack != null && attack.getActualMove() != null) {
                moves.add(attack.getActualMove().getLocalizedName());
            }
        }
        return moves;
    }

    public static String getIvSummary(Pokemon pokemon) {
        if (pokemon == null) {
            return "0/0/0/0/0/0";
        }
        return pokemon.getIVs().getStat(BattleStatsType.HP) + "/"
                + pokemon.getIVs().getStat(BattleStatsType.ATTACK) + "/"
                + pokemon.getIVs().getStat(BattleStatsType.DEFENSE) + "/"
                + pokemon.getIVs().getStat(BattleStatsType.SPECIAL_ATTACK) + "/"
                + pokemon.getIVs().getStat(BattleStatsType.SPECIAL_DEFENSE) + "/"
                + pokemon.getIVs().getStat(BattleStatsType.SPEED);
    }

    public static String getEvSummary(Pokemon pokemon) {
        if (pokemon == null) {
            return "0/0/0/0/0/0";
        }
        return pokemon.getEVs().getStat(BattleStatsType.HP) + "/"
                + pokemon.getEVs().getStat(BattleStatsType.ATTACK) + "/"
                + pokemon.getEVs().getStat(BattleStatsType.DEFENSE) + "/"
                + pokemon.getEVs().getStat(BattleStatsType.SPECIAL_ATTACK) + "/"
                + pokemon.getEVs().getStat(BattleStatsType.SPECIAL_DEFENSE) + "/"
                + pokemon.getEVs().getStat(BattleStatsType.SPEED);
    }

    public static Pokemon createPokemon(Species species) {
        return PokemonFactory.create(species);
    }

    public static Pokemon createFromSpec(String spec) {
        try {
            ParseAttempt<PokemonSpecification> attempt = PokemonSpecificationProxy.create(spec);
            if (attempt != null && attempt.get() != null) {
                return attempt.get().create();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public static boolean isFullyEvolved(Species species) {
        if (species == null || species.getDex() <= 0 || species.getName().toLowerCase(Locale.ROOT).contains("missingno")) {
            return false;
        }
        Stats form = species.getDefaultForm();
        if (form == null || form.getBattleStats() == null) {
            return false;
        }
        return form.getEvolutions().isEmpty();
    }

    public static Map<BattleStatsType, Integer> getBaseStats(Species species) {
        Map<BattleStatsType, Integer> map = new EnumMap<>(BattleStatsType.class);
        if (species != null && species.getDefaultForm() != null && species.getDefaultForm().getBattleStats() != null) {
            ImmutableBattleStats stats = species.getDefaultForm().getBattleStats();
            for (BattleStatsType type : ALL_STATS) {
                map.put(type, stats.getStat(type));
            }
        } else {
            for (BattleStatsType type : ALL_STATS) {
                map.put(type, 50);
            }
        }
        return map;
    }

    public static int getBaseStatTotal(Species species) {
        if (species == null || species.getDefaultForm() == null || species.getDefaultForm().getBattleStats() == null) {
            return 0;
        }
        ImmutableBattleStats stats = species.getDefaultForm().getBattleStats();
        int total = 0;
        for (BattleStatsType type : ALL_STATS) {
            total += stats.getStat(type);
        }
        return total;
    }

    public static int getSpeciesBaseStatTotal(String speciesName, String formName) {
        if (speciesName == null || speciesName.trim().isEmpty()) {
            return -1;
        }
        try {
            Optional<Species> resolved = resolveSpecies(speciesName);
            if (resolved.isEmpty()) {
                return -1;
            }
            Species species = resolved.get();
            Stats form = resolveForm(species, formName);
            if (form == null || form.getBattleStats() == null) {
                form = species.getDefaultForm();
            }
            if (form == null || form.getBattleStats() == null) {
                return -1;
            }
            ImmutableBattleStats stats = form.getBattleStats();
            int total = 0;
            for (BattleStatsType type : ALL_STATS) {
                total += stats.getStat(type);
            }
            return total;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static int getPokemonBaseStatTotal(Pokemon pokemon) {
        if (pokemon == null || pokemon.getSpecies() == null) {
            return -1;
        }
        try {
            Stats form = pokemon.getForm();
            if (form != null && form.getBattleStats() != null) {
                ImmutableBattleStats stats = form.getBattleStats();
                int total = 0;
                for (BattleStatsType type : ALL_STATS) {
                    total += stats.getStat(type);
                }
                return total;
            }
            return getSpeciesBaseStatTotal(pokemon.getSpecies().getName(), null);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static List<String> getTypeNames(Species species) {
        if (species == null || species.getDefaultForm() == null) {
            return List.of();
        }
        List<Holder<Type>> holders = species.getDefaultForm().getTypes();
        if (holders == null || holders.isEmpty()) {
            return List.of();
        }
        Set<String> names = new LinkedHashSet<>();
        for (Holder<Type> holder : holders) {
            String typeName = extractTypeName(holder);
            if (typeName != null && !typeName.isEmpty() && !typeName.equals("mystery")) {
                names.add(typeName);
            }
        }
        return List.copyOf(names);
    }

    private static String extractTypeName(Holder<Type> holder) {
        if (holder == null) {
            return null;
        }
        Optional<ResourceKey<Type>> key = holder.unwrapKey();
        if (key.isPresent()) {
            return key.get().location().getPath().toLowerCase(Locale.ROOT);
        }
        if (holder.isBound()) {
            return holder.value().name().getString().toLowerCase(Locale.ROOT);
        }
        return null;
    }

    public static int getGeneration(Species species) {
        if (species == null) {
            return 0;
        }
        int dex = species.getDex();
        if (dex < 1) return 0;
        if (dex <= 151) return 1;
        if (dex <= 251) return 2;
        if (dex <= 386) return 3;
        if (dex <= 493) return 4;
        if (dex <= 649) return 5;
        if (dex <= 721) return 6;
        if (dex <= 809) return 7;
        if (dex <= 905) return 8;
        return 9;
    }

    public static Pokemon buildCompetitivePokemon(
            Species species,
            DraftTier tier,
            ConfigManager.PokemonLoadout loadout,
            TierPreset preset,
            boolean shiny
    ) {
        Species resolvedSpecies = species != null ? species : PixelmonSpecies.MAGIKARP.getValueUnsafe();
        DraftTier resolvedTier = tier != null ? tier : DraftTier.IRON;
        TierPreset resolvedPreset = preset != null ? preset : ConfigManager.getTierPreset(resolvedTier);

        Pokemon pokemon = createPokemon(resolvedSpecies);
        Stats form = (loadout != null && loadout.form != null && !loadout.form.isEmpty())
                ? resolveForm(resolvedSpecies, loadout.form)
                : resolvedSpecies.getDefaultForm();
        if (form != null) {
            pokemon.setForm(form);
        }
        pokemon.setLevel(100);
        pokemon.setHeldItem(ItemStack.EMPTY);
        boolean effectiveShiny = shiny || (loadout != null && loadout.shiny);
        pokemon.setShiny(effectiveShiny);

        if (loadout != null) {
            applyLoadout(pokemon, resolvedSpecies, form, resolvedPreset, loadout);
        } else {
            applyTierPreset(pokemon, resolvedSpecies, form, resolvedPreset);
        }

        pokemon.setLevel(100);
        pokemon.heal();
        lockTournamentPokemon(pokemon);
        return pokemon;
    }

    private static void applyLoadout(
            Pokemon pokemon,
            Species species,
            Stats form,
            TierPreset fallbackPreset,
            ConfigManager.PokemonLoadout loadout
    ) {
        applyTierPreset(pokemon, species, form, fallbackPreset);

        if (loadout.ability != null && !loadout.ability.isEmpty()) {
            String cleanAbilityKey = loadout.ability.replaceAll("[^a-zA-Z0-9]", "").toLowerCase(Locale.ROOT);
            AbilityRegistry.getAbility(cleanAbilityKey).ifPresent(pokemon::setAbility);
        }

        if (loadout.nature != null && !loadout.nature.isEmpty()) {
            Nature parsed = parseNature(loadout.nature);
            if (parsed != null) {
                pokemon.setNature(parsed);
            }
        }

        if (loadout.ivs != null && !loadout.ivs.isEmpty()) {
            for (Map.Entry<String, Integer> entry : loadout.ivs.entrySet()) {
                BattleStatsType type = parseStatType(entry.getKey());
                if (type != null && entry.getValue() != null) {
                    int val = Math.max(0, Math.min(31, entry.getValue()));
                    pokemon.getIVs().setStat(type, val);
                }
            }
        }

        if (loadout.evs != null && !loadout.evs.isEmpty()) {
            for (BattleStatsType type : ALL_STATS) {
                pokemon.getEVs().setStat(type, 0);
            }
            for (Map.Entry<String, Integer> entry : loadout.evs.entrySet()) {
                BattleStatsType type = parseStatType(entry.getKey());
                if (type != null && entry.getValue() != null) {
                    int val = Math.max(0, Math.min(252, entry.getValue()));
                    pokemon.getEVs().setStat(type, val);
                }
            }
        }

        if (loadout.heldItem != null && !loadout.heldItem.isEmpty()) {
            ItemStack item = resolveItemStack(loadout.heldItem);
            if (!item.isEmpty()) {
                pokemon.setHeldItem(item);
            }
        }

        if (loadout.moves != null && !loadout.moves.isEmpty()) {
            List<Attack> customMoves = new ArrayList<>();
            Map<String, ImmutableAttack> learnable = indexLearnableMoves(form);
            for (String moveName : loadout.moves) {
                if (customMoves.size() >= 4 || moveName == null || moveName.isEmpty()) {
                    continue;
                }
                Attack attack = resolveAttack(moveName, learnable);
                if (attack != null) {
                    customMoves.add(attack);
                }
            }
            if (!customMoves.isEmpty()) {
                Moveset moveset = pokemon.getMoveset();
                moveset.clear();
                for (Attack attack : customMoves) {
                    moveset.add(attack);
                }
            }
        }
    }

    private static void applyTierPreset(Pokemon pokemon, Species species, Stats form, TierPreset preset) {
        Map<BattleStatsType, Integer> baseStats = getBaseStats(species);
        int hp = baseStats.get(BattleStatsType.HP);
        int atk = baseStats.get(BattleStatsType.ATTACK);
        int def = baseStats.get(BattleStatsType.DEFENSE);
        int spa = baseStats.get(BattleStatsType.SPECIAL_ATTACK);
        int spd = baseStats.get(BattleStatsType.SPECIAL_DEFENSE);
        int spe = baseStats.get(BattleStatsType.SPEED);

        int minIv = Math.max(0, Math.min(31, preset.getMinIv()));
        int perfectIvs = Math.max(0, Math.min(6, preset.getPerfectIvCount()));
        List<BattleStatsType> ivOrder = new ArrayList<>(Arrays.asList(ALL_STATS));
        for (BattleStatsType type : ivOrder) {
            int rolled = minIv == 31 ? 31 : minIv + RANDOM.nextInt(32 - minIv);
            pokemon.getIVs().setStat(type, rolled);
        }
        Collections.shuffle(ivOrder, RANDOM);
        for (int i = 0; i < perfectIvs; i++) {
            pokemon.getIVs().setStat(ivOrder.get(i), 31);
        }

        boolean isWall = Math.max(atk, spa) < 75 && Math.max(def, spd) >= 90;
        boolean physicalBias = atk >= spa;

        for (BattleStatsType type : ALL_STATS) {
            pokemon.getEVs().setStat(type, 0);
        }
        int remainingEvs = Math.max(0, Math.min(510, preset.getTotalEvs()));
        BattleStatsType primaryEv;
        BattleStatsType secondaryEv;
        BattleStatsType tertiaryEv;

        if (isWall) {
            primaryEv = BattleStatsType.HP;
            secondaryEv = def >= spd ? BattleStatsType.DEFENSE : BattleStatsType.SPECIAL_DEFENSE;
            tertiaryEv = def >= spd ? BattleStatsType.SPECIAL_DEFENSE : BattleStatsType.DEFENSE;
        } else if (physicalBias) {
            primaryEv = BattleStatsType.ATTACK;
            secondaryEv = spe >= 55 ? BattleStatsType.SPEED : BattleStatsType.HP;
            tertiaryEv = spe >= 55 ? BattleStatsType.HP : BattleStatsType.DEFENSE;
        } else {
            primaryEv = BattleStatsType.SPECIAL_ATTACK;
            secondaryEv = spe >= 55 ? BattleStatsType.SPEED : BattleStatsType.HP;
            tertiaryEv = spe >= 55 ? BattleStatsType.HP : BattleStatsType.SPECIAL_DEFENSE;
        }

        int firstAlloc = Math.min(252, remainingEvs);
        pokemon.getEVs().setStat(primaryEv, firstAlloc);
        remainingEvs -= firstAlloc;

        int secondAlloc = Math.min(252, remainingEvs);
        pokemon.getEVs().setStat(secondaryEv, secondAlloc);
        remainingEvs -= secondAlloc;

        if (remainingEvs > 0) {
            pokemon.getEVs().setStat(tertiaryEv, Math.min(252, remainingEvs));
        }

        if (preset.isOptimizeNature()) {
            Nature optimalNature;
            if (isWall) {
                if (def >= spd) {
                    optimalNature = spa > atk ? Nature.BOLD : Nature.IMPISH;
                } else {
                    optimalNature = spa >= atk ? Nature.CALM : Nature.CAREFUL;
                }
            } else if (physicalBias) {
                optimalNature = spe >= 80 ? Nature.JOLLY : Nature.ADAMANT;
            } else {
                optimalNature = spe >= 80 ? Nature.TIMID : Nature.MODEST;
            }
            pokemon.setNature(optimalNature);
        } else {
            pokemon.setNature(Nature.getRandomNature());
        }

        if (form != null && form.getAbilities() != null) {
            Abilities abilities = form.getAbilities();
            Ability chosenAbility = null;
            if (abilities.hasHiddenAbilities() && RANDOM.nextDouble() < preset.getHiddenAbilityChance()) {
                chosenAbility = abilities.getRandomHiddenAbility();
            }
            if (chosenAbility == null) {
                chosenAbility = abilities.getRandomAbility();
            }
            if (chosenAbility == null && abilities.getAll().length > 0) {
                chosenAbility = abilities.getAll()[0];
            }
            if (chosenAbility != null) {
                pokemon.setAbility(chosenAbility);
            }
        }

        List<ItemStack> validItems = new ArrayList<>();
        if (preset.getHeldItemPool() != null) {
            for (String itemId : preset.getHeldItemPool()) {
                ItemStack stack = resolveItemStack(itemId);
                if (!stack.isEmpty()) {
                    validItems.add(stack);
                }
            }
        }
        if (!validItems.isEmpty()) {
            pokemon.setHeldItem(validItems.get(RANDOM.nextInt(validItems.size())));
        }

        assignSmartMoveset(pokemon, species, form, preset, physicalBias);
    }

    private static void assignSmartMoveset(
            Pokemon pokemon,
            Species species,
            Stats form,
            TierPreset preset,
            boolean physicalBias
    ) {
        List<String> speciesTypes = getTypeNames(species);
        Set<ImmutableAttack> candidates = new LinkedHashSet<>();
        if (form != null && form.getMoves() != null) {
            Moves moves = form.getMoves();
            candidates.addAll(moves.getAllLevelUpMoves());
            candidates.addAll(moves.getTMMoves());
            candidates.addAll(moves.getTutorMoves());
            candidates.addAll(moves.getEggMoves());
            candidates.addAll(moves.getAllMoves());
        }

        int minPower = Math.max(0, preset.getMinMovePower());
        List<ImmutableAttack> sorted = new ArrayList<>(candidates);
        sorted.sort(Comparator.comparingInt((ImmutableAttack m) ->
                scoreMove(m, speciesTypes, physicalBias, minPower)).reversed());

        List<ImmutableAttack> selected = new ArrayList<>();
        Set<String> usedNames = new LinkedHashSet<>();

        for (ImmutableAttack move : sorted) {
            if (move == null || move.getAttackCategory() == AttackCategory.STATUS || move.getBasePower() <= 0) {
                continue;
            }
            String type = extractTypeName(move.getAttackType());
            if (type != null && speciesTypes.contains(type)) {
                String key = normalizeKey(move.getAttackName());
                if (usedNames.add(key)) {
                    selected.add(move);
                    break;
                }
            }
        }

        for (ImmutableAttack move : sorted) {
            if (selected.size() >= 4) {
                break;
            }
            if (move == null || move.getAttackCategory() == AttackCategory.STATUS) {
                continue;
            }
            String key = normalizeKey(move.getAttackName());
            if (usedNames.add(key)) {
                selected.add(move);
            }
        }

        for (ImmutableAttack move : sorted) {
            if (selected.size() >= 4) {
                break;
            }
            if (move == null) {
                continue;
            }
            String key = normalizeKey(move.getAttackName());
            if (usedNames.add(key)) {
                selected.add(move);
            }
        }

        Moveset moveset = pokemon.getMoveset();
        moveset.clear();
        for (ImmutableAttack move : selected) {
            moveset.add(new Attack(move));
        }

        if (moveset.isEmpty()) {
            if (Attack.hasAttack("Tackle")) {
                moveset.add(new Attack("Tackle"));
            } else if (Attack.hasAttack("Struggle")) {
                moveset.add(new Attack("Struggle"));
            }
        }
    }

    private static int scoreMove(
            ImmutableAttack move,
            List<String> speciesTypes,
            boolean physicalBias,
            int minMovePower
    ) {
        if (move == null) {
            return Integer.MIN_VALUE;
        }
        AttackCategory category = move.getAttackCategory();
        if (category == AttackCategory.STATUS) {
            return 25;
        }
        int basePower = Math.max(0, move.getBasePower());
        if (basePower == 0) {
            return 35;
        }
        String moveType = extractTypeName(move.getAttackType());
        boolean stab = moveType != null && speciesTypes.contains(moveType);
        boolean matchesStat = (physicalBias && category == AttackCategory.PHYSICAL)
                || (!physicalBias && category == AttackCategory.SPECIAL);

        int score = basePower;
        if (stab) score += 35;
        if (matchesStat) score += 25;
        else score -= 15;
        if (basePower >= minMovePower) score += 30;
        if (move.getAccuracy() > 0 && move.getAccuracy() < 80) score -= 15;
        return score;
    }

    private static Map<String, ImmutableAttack> indexLearnableMoves(Stats form) {
        Map<String, ImmutableAttack> map = new LinkedHashMap<>();
        if (form == null || form.getMoves() == null) {
            return map;
        }
        for (ImmutableAttack move : form.getMoves().getAllMoves()) {
            if (move != null && move.getAttackName() != null) {
                map.put(normalizeKey(move.getAttackName()), move);
            }
        }
        return map;
    }

    private static Attack resolveAttack(String moveName, Map<String, ImmutableAttack> learnable) {
        ImmutableAttack match = learnable.get(normalizeKey(moveName));
        if (match != null) {
            return new Attack(match);
        }
        if (Attack.hasAttack(moveName)) {
            return new Attack(moveName);
        }
        String spaced = moveName.replace('_', ' ');
        if (Attack.hasAttack(spaced)) {
            return new Attack(spaced);
        }
        return null;
    }

    private static ItemStack resolveItemStack(String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return ItemStack.EMPTY;
        }
        try {
            ResourceLocation res = ResourceLocation.tryParse(itemId.trim());
            if (res != null) {
                Item item = BuiltInRegistries.ITEM.get(res);
                if (item != Items.AIR) {
                    return new ItemStack(item);
                }
            }
        } catch (Exception ignored) {
        }
        return ItemStack.EMPTY;
    }

    private static Nature parseNature(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        Nature direct = Nature.natureFromString(value.trim());
        if (direct != null) {
            return direct;
        }
        try {
            return Nature.valueOf(value.trim().toUpperCase(Locale.ROOT).replace(" ", ""));
        } catch (Exception ignored) {
            return null;
        }
    }

    private static BattleStatsType parseStatType(String key) {
        if (key == null) return null;
        String k = key.toLowerCase(Locale.ROOT).replace("_", "").replace(" ", "");
        if (k.equals("hp")) return BattleStatsType.HP;
        if (k.equals("attack") || k.equals("atk")) return BattleStatsType.ATTACK;
        if (k.equals("defense") || k.equals("def")) return BattleStatsType.DEFENSE;
        if (k.equals("spatk") || k.equals("specialattack") || k.equals("spa")) return BattleStatsType.SPECIAL_ATTACK;
        if (k.equals("spdef") || k.equals("specialdefense") || k.equals("spd")) return BattleStatsType.SPECIAL_DEFENSE;
        if (k.equals("speed") || k.equals("spe")) return BattleStatsType.SPEED;
        return null;
    }

    private static String normalizeKey(String value) {
        if (value == null) return "";
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    public static Optional<Species> resolveSpecies(String speciesName) {
        if (speciesName == null || speciesName.trim().isEmpty()) {
            return Optional.empty();
        }
        String trimmed = speciesName.trim();
        try {
            Optional<Species> direct = PixelmonSpecies.fromName(trimmed).getValue();
            if (direct.isPresent()) {
                return direct;
            }
        } catch (Throwable ignored) {
        }
        String targetKey = normalizeKey(trimmed);
        try {
            for (Species s : PixelmonSpecies.getAll()) {
                if (s != null && s.getName() != null) {
                    if (s.getName().equalsIgnoreCase(trimmed) || normalizeKey(s.getName()).equals(targetKey)) {
                        return Optional.of(s);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return Optional.empty();
    }

    public static Stats resolveForm(Species species, String formName) {
        if (species == null) {
            return null;
        }
        if (formName != null && !formName.trim().isEmpty()) {
            String trimmed = formName.trim();
            try {
                Stats direct = species.getForm(trimmed);
                if (direct != null) {
                    return direct;
                }
            } catch (Throwable ignored) {
            }
            String targetKey = normalizeKey(trimmed);
            String altKey = alternateFormKey(targetKey);
            try {
                List<Stats> forms = species.getForms();
                if (forms != null) {
                    for (Stats f : forms) {
                        if (f != null && f.getName() != null) {
                            String candidateKey = normalizeKey(f.getName());
                            if (f.getName().equalsIgnoreCase(trimmed)
                                    || candidateKey.equals(targetKey)
                                    || (!altKey.isEmpty() && candidateKey.equals(altKey))) {
                                return f;
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return species.getDefaultForm();
    }

    private static String alternateFormKey(String key) {
        return switch (key) {
            case "alola" -> "alolan";
            case "alolan" -> "alola";
            case "galar" -> "galarian";
            case "galarian" -> "galar";
            case "hisui" -> "hisuian";
            case "hisuian" -> "hisui";
            case "paldea" -> "paldean";
            case "paldean" -> "paldea";
            default -> "";
        };
    }

    public static boolean isValidSpecies(String speciesName) {
        return resolveSpecies(speciesName).isPresent();
    }

    public static boolean isValidMove(String moveName) {
        if (moveName == null || moveName.trim().isEmpty()) {
            return false;
        }
        String trimmed = moveName.trim();
        try {
            if (Attack.hasAttack(trimmed)) {
                return true;
            }
            String spaced = trimmed.replace('_', ' ');
            if (Attack.hasAttack(spaced)) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static List<String> getAvailableForms(String speciesName) {
        Optional<Species> opt = resolveSpecies(speciesName);
        if (opt.isEmpty()) {
            return List.of();
        }
        Set<String> names = new LinkedHashSet<>();
        try {
            List<Stats> forms = opt.get().getForms();
            if (forms != null) {
                for (Stats form : forms) {
                    if (form != null && form.getName() != null && !form.getName().trim().isEmpty()) {
                        names.add(form.getName().trim());
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return List.copyOf(names);
    }

    public static List<String> getLegalAbilities(String speciesName, String formName) {
        Optional<Species> opt = resolveSpecies(speciesName);
        if (opt.isEmpty()) {
            return List.of();
        }
        Stats form = resolveForm(opt.get(), formName);
        if (form == null || form.getAbilities() == null) {
            return List.of();
        }
        Set<String> names = new LinkedHashSet<>();
        try {
            Ability[] all = form.getAbilities().getAll();
            if (all != null) {
                for (Ability ability : all) {
                    if (ability != null && ability.getName() != null && !ability.getName().trim().isEmpty()) {
                        names.add(ability.getName().trim());
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return List.copyOf(names);
    }

    public static List<String> getLegalLearnsetMoves(String speciesName, String formName) {
        Optional<Species> opt = resolveSpecies(speciesName);
        if (opt.isEmpty()) {
            return List.of();
        }
        Stats form = resolveForm(opt.get(), formName);
        if (form == null || form.getMoves() == null) {
            return List.of();
        }
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Moves moves = form.getMoves();
        collectMoveNames(moves.getAllLevelUpMoves(), names);
        collectMoveNames(moves.getTMMoves(), names);
        collectMoveNames(moves.getAllTMTRHMMoves(), names);
        collectMoveNames(moves.getTutorMoves(), names);
        collectMoveNames(moves.getEggMoves(), names);
        collectMoveNames(moves.getTransferMoves(), names);
        collectMoveNames(moves.getHMMoves(), names);
        collectMoveNames(moves.getAllMoves(), names);
        return List.copyOf(names);
    }

    private static void collectMoveNames(Collection<ImmutableAttack> attacks, Set<String> out) {
        if (attacks == null) {
            return;
        }
        for (ImmutableAttack atk : attacks) {
            if (atk != null && atk.getAttackName() != null && !atk.getAttackName().trim().isEmpty()) {
                out.add(atk.getAttackName().trim());
            }
        }
    }

    public static Optional<LoadoutRepository.LoadoutEntry> extractLoadoutFromPartySlot(ServerPlayer player, int slotIndex) {
        if (player == null || slotIndex < 0 || slotIndex >= 6) {
            return Optional.empty();
        }
        PlayerPartyStorage party = getParty(player);
        if (party == null) {
            return Optional.empty();
        }
        Pokemon pokemon = party.get(slotIndex);
        if (pokemon == null || pokemon.getSpecies() == null) {
            return Optional.empty();
        }

        LoadoutRepository.LoadoutEntry entry = new LoadoutRepository.LoadoutEntry();
        entry.species = pokemon.getSpecies().getName() != null ? pokemon.getSpecies().getName() : "";
        String formName = "";
        try {
            if (pokemon.getFormName() != null && !pokemon.getFormName().trim().isEmpty()) {
                formName = pokemon.getFormName().trim();
            } else if (pokemon.getForm() != null && pokemon.getForm().getName() != null) {
                formName = pokemon.getForm().getName().trim();
            }
        } catch (Throwable ignored) {
        }
        entry.form = formName;
        entry.ability = pokemon.getAbilityName() != null ? pokemon.getAbilityName() : "";
        entry.nature = getNatureName(pokemon);

        ItemStack held = pokemon.getHeldItem();
        if (held != null && !held.isEmpty()) {
            ResourceLocation itemKey = BuiltInRegistries.ITEM.getKey(held.getItem());
            entry.heldItem = itemKey != null ? itemKey.toString() : "";
        } else {
            entry.heldItem = "";
        }

        List<String> extractedMoves = new ArrayList<>();
        if (pokemon.getMoveset() != null) {
            for (Attack attack : pokemon.getMoveset()) {
                if (attack != null && attack.getActualMove() != null && attack.getActualMove().getAttackName() != null) {
                    extractedMoves.add(attack.getActualMove().getAttackName());
                }
            }
        }
        entry.moves = extractedMoves;

        Map<String, Integer> ivs = new LinkedHashMap<>();
        Map<String, Integer> evs = new LinkedHashMap<>();
        String[] statKeys = {"hp", "attack", "defense", "spatk", "spdef", "speed"};
        for (int i = 0; i < ALL_STATS.length; i++) {
            BattleStatsType type = ALL_STATS[i];
            ivs.put(statKeys[i], pokemon.getIVs().getStat(type));
            evs.put(statKeys[i], pokemon.getEVs().getStat(type));
        }
        entry.ivs = ivs;
        entry.evs = evs;
        entry.shiny = pokemon.isShiny();
        entry.captainOnly = false;
        entry.weight = 1.0;
        return Optional.of(entry);
    }

    public static ItemStack createSpeciesSprite(String speciesName, String formName, boolean shiny) {
        Optional<Species> opt = resolveSpecies(speciesName);
        if (opt.isEmpty()) {
            return ItemStack.EMPTY;
        }
        try {
            Pokemon pokemon = createPokemon(opt.get());
            if (pokemon == null) {
                return ItemStack.EMPTY;
            }
            Stats form = resolveForm(opt.get(), formName);
            if (form != null) {
                pokemon.setForm(form);
            }
            pokemon.setShiny(shiny);
            ItemStack sprite = getPhotoItem(pokemon);
            return sprite != null ? sprite : ItemStack.EMPTY;
        } catch (Throwable ignored) {
            return ItemStack.EMPTY;
        }
    }

    public static Optional<LoadoutRepository.LoadoutEntry> createDefaultLoadoutEntry(String speciesName) {
        Optional<Species> opt = resolveSpecies(speciesName);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        Species species = opt.get();
        Pokemon built = buildCompetitivePokemon(species, DraftTier.IRON, null, null, false);
        LoadoutRepository.LoadoutEntry entry = new LoadoutRepository.LoadoutEntry();
        entry.species = species.getName();
        entry.form = "";

        List<String> legalAbilities = getLegalAbilities(entry.species, "");
        String builtAbility = built.getAbilityName() != null ? built.getAbilityName() : "";
        entry.ability = !legalAbilities.isEmpty() ? legalAbilities.get(0) : builtAbility;

        entry.nature = getNatureName(built);
        entry.heldItem = "";

        List<String> extractedMoves = new ArrayList<>();
        if (built.getMoveset() != null) {
            for (Attack attack : built.getMoveset()) {
                if (attack != null && attack.getActualMove() != null && attack.getActualMove().getAttackName() != null) {
                    extractedMoves.add(attack.getActualMove().getAttackName());
                }
            }
        }
        if (extractedMoves.isEmpty()) {
            List<String> learnset = getLegalLearnsetMoves(entry.species, "");
            for (int i = 0; i < Math.min(4, learnset.size()); i++) {
                extractedMoves.add(learnset.get(i));
            }
        }
        entry.moves = extractedMoves;

        Map<String, Integer> ivs = new LinkedHashMap<>();
        Map<String, Integer> evs = new LinkedHashMap<>();
        String[] statKeys = {"hp", "attack", "defense", "spatk", "spdef", "speed"};
        for (int i = 0; i < ALL_STATS.length; i++) {
            ivs.put(statKeys[i], 31);
            evs.put(statKeys[i], built.getEVs().getStat(ALL_STATS[i]));
        }
        entry.ivs = ivs;
        entry.evs = evs;
        entry.shiny = false;
        entry.captainOnly = false;
        entry.weight = 1.0;
        return Optional.of(entry);
    }

    public static int getSpeciesBaseStatTotal(String speciesName) {
        return resolveSpecies(speciesName).map(PixelmonCompat::getBaseStatTotal).orElse(0);
    }

    public static List<String> getSpeciesTypeNames(String speciesName) {
        return resolveSpecies(speciesName).map(PixelmonCompat::getTypeNames).orElse(List.of());
    }

    public static ItemStack getOptionPreviewSprite(DraftOption option) {
        if (option == null || option.getPreviewPokemon() == null) {
            return ItemStack.EMPTY;
        }
        ItemStack sprite = getPhotoItem(option.getPreviewPokemon());
        return sprite != null ? sprite : ItemStack.EMPTY;
    }

    public static boolean isOptionPreviewShiny(DraftOption option) {
        return option != null && option.getPreviewPokemon() != null && option.getPreviewPokemon().isShiny();
    }

    public static String getOptionAbilityName(DraftOption option) {
        return option != null && option.getPreviewPokemon() != null ? getAbilityName(option.getPreviewPokemon()) : "None";
    }

    public static String getOptionNatureName(DraftOption option) {
        return option != null && option.getPreviewPokemon() != null ? getNatureName(option.getPreviewPokemon()) : "Hardy";
    }

    public static String getOptionHeldItemName(DraftOption option) {
        return option != null && option.getPreviewPokemon() != null ? getHeldItemName(option.getPreviewPokemon()) : "None";
    }

    public static String getOptionIvSummary(DraftOption option) {
        return option != null && option.getPreviewPokemon() != null ? getIvSummary(option.getPreviewPokemon()) : "0/0/0/0/0/0";
    }

    public static String getOptionEvSummary(DraftOption option) {
        return option != null && option.getPreviewPokemon() != null ? getEvSummary(option.getPreviewPokemon()) : "0/0/0/0/0/0";
    }

    public static List<String> getOptionMoveNames(DraftOption option) {
        return option != null && option.getPreviewPokemon() != null ? getMoveNames(option.getPreviewPokemon()) : List.of();
    }

    public static ItemStack getSlotSprite(DraftedSlot slot) {
        if (slot == null || slot.getPokemon() == null) {
            return ItemStack.EMPTY;
        }
        ItemStack sprite = getPhotoItem(slot.getPokemon());
        return sprite != null ? sprite : ItemStack.EMPTY;
    }

    public static String getSlotSpeciesName(DraftedSlot slot) {
        if (slot == null) {
            return "Unknown";
        }
        if (slot.getSpecies() != null && slot.getSpecies().getName() != null) {
            return slot.getSpecies().getName();
        }
        return slot.getPokemon() != null ? getPokemonName(slot.getPokemon()) : "Unknown";
    }

    public static String getSlotAbilityName(DraftedSlot slot) {
        return slot != null && slot.getPokemon() != null ? getAbilityName(slot.getPokemon()) : "None";
    }

    public static String getSlotNatureName(DraftedSlot slot) {
        return slot != null && slot.getPokemon() != null ? getNatureName(slot.getPokemon()) : "Hardy";
    }

    public static String getSlotHeldItemName(DraftedSlot slot) {
        return slot != null && slot.getPokemon() != null ? getHeldItemName(slot.getPokemon()) : "None";
    }

    public static String getSlotIvSummary(DraftedSlot slot) {
        return slot != null && slot.getPokemon() != null ? getIvSummary(slot.getPokemon()) : "0/0/0/0/0/0";
    }

    public static String getSlotEvSummary(DraftedSlot slot) {
        return slot != null && slot.getPokemon() != null ? getEvSummary(slot.getPokemon()) : "0/0/0/0/0/0";
    }

    public static List<String> getSlotMoveNames(DraftedSlot slot) {
        return slot != null && slot.getPokemon() != null ? getMoveNames(slot.getPokemon()) : List.of();
    }

    public static boolean isSlotShiny(DraftedSlot slot) {
        return slot != null && slot.getPokemon() != null && slot.getPokemon().isShiny();
    }

    public static ItemStack resolveHeldItemStack(String itemId) {
        return resolveItemStack(itemId);
    }

    public static List<String> validateLoadoutDryRun(LoadoutRepository.LoadoutEntry entry, DraftTier tier) {
        List<String> lines = new ArrayList<>();
        if (entry == null) {
            lines.add("§cFAIL: Loadout entry is null.");
            return lines;
        }
        Optional<Species> spOpt = resolveSpecies(entry.species);
        if (spOpt.isEmpty()) {
            lines.add("§cFAIL: Unknown species \"" + entry.species + "\".");
            return lines;
        }
        Species sp = spOpt.get();
        DraftTier resolvedTier = tier != null ? tier : DraftTier.IRON;
        Pokemon built = buildCompetitivePokemon(sp, resolvedTier, entry, ConfigManager.getTierPreset(resolvedTier), entry.shiny);

        lines.add("§aPASS §7Species: §f" + sp.getName() + " §8(Form: "
                + (entry.form == null || entry.form.isEmpty() ? "Default" : entry.form) + ")");

        if (entry.ability != null && !entry.ability.isEmpty()) {
            String reqKey = normalizeKey(entry.ability);
            String gotKey = normalizeKey(getAbilityName(built));
            if (reqKey.equals(gotKey)) {
                lines.add("§aPASS §7Ability: §b" + getAbilityName(built));
            } else {
                lines.add("§eWARN §7Ability \"" + entry.ability + "\" did not match registry -> built with §b" + getAbilityName(built));
            }
        } else {
            lines.add("§eWARN §7Ability: Default (§b" + getAbilityName(built) + "§7)");
        }

        if (entry.heldItem != null && !entry.heldItem.isEmpty()) {
            ItemStack item = resolveItemStack(entry.heldItem);
            if (!item.isEmpty()) {
                lines.add("§aPASS §7Held Item: §b" + item.getHoverName().getString() + " §8(" + entry.heldItem + ")");
            } else {
                lines.add("§cWARN §7Held Item \"" + entry.heldItem + "\" was not found in item registry.");
            }
        } else {
            lines.add("§7INFO §7Held Item: None");
        }

        List<String> builtMoves = new ArrayList<>();
        if (built.getMoveset() != null) {
            for (Attack atk : built.getMoveset()) {
                if (atk != null && atk.getActualMove() != null && atk.getActualMove().getAttackName() != null) {
                    builtMoves.add(atk.getActualMove().getAttackName());
                }
            }
        }
        if (entry.moves == null || entry.moves.isEmpty()) {
            lines.add("§eWARN §7No custom moves configured; auto-filled: §a" + String.join(", ", builtMoves));
        } else {
            Stats form = resolveForm(sp, entry.form);
            Map<String, ImmutableAttack> learnable = indexLearnableMoves(form);
            List<String> unresolved = new ArrayList<>();
            for (String m : entry.moves) {
                if (m != null && !m.trim().isEmpty() && resolveAttack(m.trim(), learnable) == null) {
                    unresolved.add(m.trim());
                }
            }
            if (unresolved.isEmpty()) {
                lines.add("§aPASS §7Moves (" + builtMoves.size() + "): §a" + String.join(", ", builtMoves));
            } else {
                lines.add("§cWARN §7Unresolved moves: §e" + String.join(", ", unresolved)
                        + " §8| Active: " + String.join(", ", builtMoves));
            }
        }
        return lines;
    }

    public static CompletableFuture<BigDecimal> getBalance(ServerPlayer player) {
        return getBalance(player != null ? player.getUUID() : null);
    }

    public static CompletableFuture<BigDecimal> getBalance(UUID playerUUID) {
        if (playerUUID == null) {
            return CompletableFuture.completedFuture(null);
        }
        return BankAccountProxy.getBankAccount(playerUUID).handle((account, error) -> {
            if (error != null || account == null) {
                return null;
            }
            return account.getBalance();
        });
    }

    public static CompletableFuture<Boolean> withdraw(ServerPlayer player, BigDecimal amount) {
        return withdraw(player != null ? player.getUUID() : null, amount);
    }

    public static CompletableFuture<Boolean> withdraw(UUID playerUUID, BigDecimal amount) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        if (playerUUID == null) {
            result.complete(false);
            return result;
        }
        BankAccountProxy.getBankAccount(playerUUID).whenComplete((account, error) -> {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            Runnable action = () -> {
                if (error != null || account == null || account.getBalance().compareTo(amount) < 0) {
                    result.complete(false);
                    return;
                }
                result.complete(account.take(amount));
            };
            if (server != null) {
                server.execute(action);
            } else {
                action.run();
            }
        });
        return result;
    }

    public static CompletableFuture<Boolean> deposit(UUID playerUUID, BigDecimal amount) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        BankAccountProxy.getBankAccount(playerUUID).whenComplete((account, error) -> {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            Runnable action = () -> {
                if (error != null || account == null) {
                    result.complete(false);
                    return;
                }
                result.complete(account.add(amount));
            };
            if (server != null) {
                server.execute(action);
            } else {
                action.run();
            }
        });
        return result;
    }

    public static CompletableFuture<Boolean> deposit(ServerPlayer player, BigDecimal amount) {
        return deposit(player.getUUID(), amount);
    }

    public static PreMatchBattleStatus preparePlayerForMatch(ServerPlayer player) {
        if (player == null) {
            return PreMatchBattleStatus.CLEAR;
        }
        BattleController bc = BattleRegistry.getBattle(player);
        if (bc == null) {
            if (BattleRegistry.inBattle(player)) {
                BattleRegistry.unregisterPlayer(player.getUUID());
                return PreMatchBattleStatus.ENDED_NON_PVP;
            }
            return PreMatchBattleStatus.CLEAR;
        }
        boolean isPvp = false;
        try {
            if (bc.isPvP()) {
                isPvp = true;
            } else {
                List<PlayerParticipant> players = bc.getPlayers();
                Set<UUID> distinctPlayers = new LinkedHashSet<>();
                if (players != null) {
                    for (PlayerParticipant pp : players) {
                        if (pp != null && pp.player != null) {
                            distinctPlayers.add(pp.player.getUUID());
                        }
                    }
                }
                if (distinctPlayers.size() >= 2) {
                    isPvp = true;
                }
            }
        } catch (Throwable ignored) {
        }
        if (isPvp) {
            return PreMatchBattleStatus.BLOCKED_PVP;
        }
        try {
            bc.endBattleWithoutXP();
        } catch (Throwable t) {
            try {
                bc.endBattle(BattleEndCause.FORCE);
            } catch (Throwable ignored) {
            }
        }
        try {
            BattleRegistry.deRegisterBattle(bc);
        } catch (Throwable ignored) {
        }
        if (BattleRegistry.inBattle(player)) {
            BattleRegistry.unregisterPlayer(player.getUUID());
        }
        return PreMatchBattleStatus.ENDED_NON_PVP;
    }

    public static boolean startPvpBattle(ServerPlayer p1, ServerPlayer p2) {
        return startPvpBattle(p1, p2, ConfigManager.battleTurnTimeSeconds);
    }

    public static boolean startPvpBattle(ServerPlayer p1, ServerPlayer p2, int turnTimeSeconds) {
        if (p1 == null || p2 == null || p1.server == null) {
            return false;
        }
        try {
            PlayerParticipant part1 = new PlayerParticipant(p1);
            PlayerParticipant part2 = new PlayerParticipant(p2);
            BattleBuilder builder = BattleBuilder.builder()
                    .teamOne(part1)
                    .teamTwo(part2)
                    .setBattleType(BattleType.SINGLE)
                    .set(ContextKeys.LEVEL_CAP, 100)
                    .set(ContextKeys.RAISE_TO_CAP, true)
                    .set(ContextKeys.FULL_HEAL, true)
                    .set(ContextKeys.BAG_CLAUSE, true)
                    .set(ContextKeys.TURN_TIME, Math.max(10, turnTimeSeconds))
                    .set(ContextKeys.TEAM_PREVIEW, false)
                    .disableExp()
                    .startSync()
                    .registryAccess(p1.server.registryAccess());

            p1.server.registryAccess()
                    .registry(PixelmonRegistry.BATTLE_RULE_REGISTRY)
                    .flatMap(reg -> reg.getOptional(ResourceLocation.fromNamespaceAndPath("pixelmon", "bag")))
                    .ifPresent(builder::withRule);

            CompletableFuture<BattleController> future = builder.start();
            if (future == null) {
                return false;
            }
            BattleController controller = future.isDone() ? future.getNow(null) : future.join();
            return controller != null;
        } catch (Throwable t) {
            t.printStackTrace();
            return false;
        }
    }

    public record BattleStandings(int p1Alive, double p1HpPercentSum, int p2Alive, double p2HpPercentSum) {
    }

    private static BiConsumer<UUID, Double> battleDamageTracker;

    public static void setBattleDamageTracker(BiConsumer<UUID, Double> tracker) {
        battleDamageTracker = tracker;
    }

    public static BattleStandings recordBattleSnapshot(ServerPlayer p1, ServerPlayer p2) {
        BattleController bc = p1 != null ? BattleRegistry.getBattle(p1) : null;
        if (bc == null && p2 != null) {
            bc = BattleRegistry.getBattle(p2);
        }

        double[] s1 = readParticipantSnapshot(bc, p1);
        double[] s2 = readParticipantSnapshot(bc, p2);
        return new BattleStandings((int) s1[0], s1[1], (int) s2[0], s2[1]);
    }

    private static double[] readParticipantSnapshot(BattleController bc, ServerPlayer player) {
        if (player == null) {
            return new double[]{0.0, 0.0};
        }
        if (bc != null) {
            PlayerParticipant pp = bc.getPlayer(player);
            if (pp != null && pp.allPokemon != null) {
                int alive = 0;
                double hpPctSum = 0.0;
                for (PixelmonWrapper pw : pp.allPokemon) {
                    if (pw == null) {
                        continue;
                    }
                    int hp = Math.max(0, pw.getHealth());
                    int maxHp = Math.max(1, pw.getMaxHealth());
                    if (hp > 0) {
                        alive++;
                        hpPctSum += (hp * 100.0) / maxHp;
                    }
                }
                return new double[]{alive, hpPctSum};
            }
        }
        PlayerPartyStorage party = getParty(player);
        if (party != null) {
            int alive = 0;
            double hpPctSum = 0.0;
            for (int i = 0; i < 6; i++) {
                Pokemon pk = party.get(i);
                if (pk == null) {
                    continue;
                }
                int hp = Math.max(0, pk.getHealth());
                int maxHp = Math.max(1, pk.getMaxHealth());
                if (hp > 0) {
                    alive++;
                    hpPctSum += (hp * 100.0) / maxHp;
                }
            }
            return new double[]{alive, hpPctSum};
        }
        return new double[]{0.0, 0.0};
    }

    public static void forceEndBattle(ServerPlayer p1, ServerPlayer p2) {
        BattleController bc = p1 != null ? BattleRegistry.getBattle(p1) : null;
        if (bc == null && p2 != null) {
            bc = BattleRegistry.getBattle(p2);
        }
        if (bc != null) {
            try {
                bc.endBattle(BattleEndCause.FORCE);
            } catch (Throwable t) {
                try {
                    bc.getClass().getMethod("endBattle").invoke(bc);
                } catch (Throwable ignored) {
                }
            }
            try {
                BattleRegistry.deRegisterBattle(bc);
            } catch (Throwable ignored) {
            }
        }
        if (p1 != null && BattleRegistry.inBattle(p1)) {
            BattleRegistry.unregisterPlayer(p1.getUUID());
        }
        if (p2 != null && BattleRegistry.inBattle(p2)) {
            BattleRegistry.unregisterPlayer(p2.getUUID());
        }
    }

    public static boolean hasActivePixelmonBattle(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        try {
            return BattleRegistry.getBattle(player) != null || BattleRegistry.inBattle(player);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void clearPlayerBattleState(ServerPlayer player) {
        if (player == null) {
            return;
        }
        BattleController bc = null;
        try {
            bc = BattleRegistry.getBattle(player);
        } catch (Throwable ignored) {
        }
        if (bc != null) {
            try {
                bc.endBattle(BattleEndCause.FORCE);
            } catch (Throwable t) {
                try {
                    bc.endBattleWithoutXP();
                } catch (Throwable ignored) {
                }
            }
            try {
                BattleRegistry.deRegisterBattle(bc);
            } catch (Throwable ignored) {
            }
        }
        try {
            if (BattleRegistry.inBattle(player)) {
                BattleRegistry.unregisterPlayer(player.getUUID());
            }
        } catch (Throwable ignored) {
        }
    }

    public static void resetPlayerCameraAndState(ServerPlayer player) {
        resetPlayerCameraAndState(player, false);
    }

    public static void resetPlayerCameraAndState(ServerPlayer player, boolean preserveSpectator) {
        if (player == null || player.hasDisconnected()) {
            return;
        }
        try {
            player.stopRiding();
        } catch (Throwable ignored) {
        }
        try {
            player.setCamera(player);
        } catch (Throwable ignored) {
        }
        try {
            if (player.connection != null) {
                player.connection.send(new ClientboundSetCameraPacket(player));
            }
        } catch (Throwable ignored) {
        }
        try {
            if (player.gameMode != null
                    && player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR
                    && !preserveSpectator
                    && !player.hasPermissions(2)) {
                player.setGameMode(GameType.SURVIVAL);
            }
        } catch (Throwable ignored) {
        }
        try {
            player.onUpdateAbilities();
            player.hurtMarked = true;
        } catch (Throwable ignored) {
        }
        try {
            PacketDistributor.sendToPlayer(player, new ExitBattlePacket(true));
            PacketDistributor.sendToPlayer(player, new CloseBattlePacket());
        } catch (Throwable ignored) {
        }
    }

    public static ItemStack createDraftConsoleIcon(boolean useResourcePack, int packModelData) {
        if (useResourcePack && packModelData > 0) {
            return new ItemStack(Items.PAPER);
        }
        ItemStack stack = resolveItemStack("pixelmon:master_ball");
        return stack.isEmpty() ? new ItemStack(Items.NETHER_STAR) : stack;
    }

    public static boolean isBlockedMachineBlock(Block block) {
        return block instanceof PCBlock
                || block instanceof TradeMachineBlock
                || block instanceof HealerBlock
                || block instanceof CloningMachineBlock;
    }

    public static boolean isBlockedStorageOrDisplayBlock(Block block) {
        if (block == null) {
            return false;
        }
        if (isBlockedMachineBlock(block)
                || block instanceof ChestBlock
                || block instanceof BarrelBlock
                || block instanceof ShulkerBoxBlock
                || block instanceof EnderChestBlock
                || block instanceof HopperBlock) {
            return true;
        }
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
        if (key != null && "pixelmon".equals(key.getNamespace())) {
            String path = key.getPath();
            return "poke_ball_stand".equals(path) || path.contains("display") || path.contains("fossil");
        }
        return false;
    }

    public static void registerPixelmonBus(Object listener) {
        Pixelmon.EVENT_BUS.register(listener);
    }

    public static void registerTournamentGuards(Predicate<UUID> isInActiveTournament) {
        registerTournamentGuards(isInActiveTournament, isInActiveTournament, uuid -> false);
    }

    public static void registerTournamentGuards(Predicate<UUID> isInActiveTournament, Predicate<UUID> isInTournamentBattle) {
        registerTournamentGuards(isInActiveTournament, isInTournamentBattle, uuid -> false);
    }

    public static void registerTournamentGuards(
            Predicate<UUID> isInActiveTournament,
            Predicate<UUID> isInTournamentBattle,
            Predicate<UUID> isPlayerSwapped
    ) {
        Pixelmon.EVENT_BUS.register(new PixelmonGuardListener(isInActiveTournament, isInTournamentBattle, isPlayerSwapped));
    }

    public static final class PixelmonGuardListener {
        private final Predicate<UUID> isInActiveTournament;
        private final Predicate<UUID> isInTournamentBattle;
        private final Predicate<UUID> isPlayerSwapped;

        private PixelmonGuardListener(
                Predicate<UUID> isInActiveTournament,
                Predicate<UUID> isInTournamentBattle,
                Predicate<UUID> isPlayerSwapped
        ) {
            this.isInActiveTournament = isInActiveTournament;
            this.isInTournamentBattle = isInTournamentBattle;
            this.isPlayerSwapped = isPlayerSwapped;
        }

        private boolean isLockedPlayer(UUID uuid) {
            return uuid != null && (isInActiveTournament.test(uuid) || isPlayerSwapped.test(uuid));
        }

        @SubscribeEvent
        public void onHeldItemChanged(HeldItemChangedEvent.Pre event) {
            ServerPlayer player = event.getPlayer();
            if (player != null && isPlayerSwapped.test(player.getUUID())) {
                event.setCanceled(true);
                player.sendSystemMessage(Component.literal("§cYou cannot take or change held items on temporary tournament Pokemon."));
            }
        }

        @SubscribeEvent
        public void onPokemonSendOut(PokemonSendOutEvent.Pre event) {
            ServerPlayer player = event.getPlayer();
            if (player != null && isPlayerSwapped.test(player.getUUID()) && !isInTournamentBattle.test(player.getUUID())) {
                event.setCanceled(true);
                player.sendSystemMessage(Component.literal("§cYou cannot send out temporary tournament Pokemon outside a tournament battle."));
            }
        }

        @SubscribeEvent
        public void onPokeBallImpact(PokeBallImpactEvent event) {
            if (event.getPokeBall() == null) {
                return;
            }
            UUID ownerId = event.getPokeBall().getOwnerId();
            if (ownerId != null && isLockedPlayer(ownerId)) {
                event.setCanceled(true);
                return;
            }
            if (event.getPokeBall().getThrower() instanceof ServerPlayer thrower && isLockedPlayer(thrower.getUUID())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public void onPixelmonTrade(PixelmonTradeEvent.Pre event) {
            boolean p1Blocked = event.getPlayer1() != null && isLockedPlayer(event.getPlayer1().getUUID());
            boolean p2Blocked = event.getPlayer2() != null && isLockedPlayer(event.getPlayer2().getUUID());
            if (p1Blocked || p2Blocked) {
                event.setCanceled(true);
                if (p1Blocked && event.getPlayer1() instanceof ServerPlayer sp1) {
                    sp1.sendSystemMessage(Component.literal("§cTrading is disabled during an active tournament."));
                }
                if (p2Blocked && event.getPlayer2() instanceof ServerPlayer sp2) {
                    sp2.sendSystemMessage(Component.literal("§cTrading is disabled during an active tournament."));
                }
            }
        }

        @SubscribeEvent
        public void onAttackDamage(AttackEvent.Damage event) {
            if (battleDamageTracker == null || event.user == null) {
                return;
            }
            ServerPlayer attacker = event.user.getPlayerOwner();
            if (attacker != null && isInTournamentBattle.test(attacker.getUUID()) && event.damage > 0.0) {
                battleDamageTracker.accept(attacker.getUUID(), event.damage);
            }
        }

        @SubscribeEvent
        public void onPokemonReceived(PokemonReceivedEvent event) {
            ServerPlayer player = event.getPlayer();
            if (player != null && isLockedPlayer(player.getUUID())) {
                event.setCanceled(true);
                player.sendSystemMessage(Component.literal("§cYou cannot receive Pokemon during an active tournament."));
            }
        }

        @SubscribeEvent
        public void onCollectBagItems(BagItemEvent.CollectItems.Pre event) {
            ServerPlayer player = event.getPlayer();
            if (player != null && isInTournamentBattle.test(player.getUUID())) {
                event.setItems(List.of());
                player.displayClientMessage(Component.literal("§cBag usage is banned in PokeDraft Arena battles!"), true);
            }
        }

        @SubscribeEvent
        public void onSelectBagItem(BagItemEvent.SelectItem.Pre event) {
            ServerPlayer player = event.getPlayer();
            if (player != null && isInTournamentBattle.test(player.getUUID())) {
                event.setFoundItem(ItemStack.EMPTY);
                event.setCanceled(true);
                player.sendSystemMessage(Component.literal("§cBag usage is banned in PokeDraft Arena battles!"));
            }
        }

        @SubscribeEvent
        public void onUseBattleItem(UseBattleItemEvent event) {
            if (event.getParticipant() instanceof PlayerParticipant pp && pp.player != null) {
                if (isInTournamentBattle.test(pp.player.getUUID())) {
                    event.setCanceled(true);
                    pp.player.sendSystemMessage(Component.literal("§cBag usage is banned in PokeDraft Arena battles!"));
                }
            }
        }

        @SubscribeEvent
        public void onThrowPokeball(ThrowPokeballEvent event) {
            if (event.player != null && isLockedPlayer(event.player.getUUID())) {
                event.setCanceled(true);
                event.player.sendSystemMessage(Component.literal("§cYou cannot throw PokeBalls during an active tournament."));
            }
        }

        @SubscribeEvent
        public void onDrop(DropEvent event) {
            if (event.player != null && isLockedPlayer(event.player.getUUID())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public void onBlockBattleStart(PixelmonBlockStartingBattleEvent event) {
            if (event.player != null && isLockedPlayer(event.player.getUUID())) {
                event.setCanceled(true);
            }
        }
    }
}
