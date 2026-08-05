package com.rarecandy.rtourna.model;

import com.pixelmonmod.api.parsing.ParseAttempt;
import com.pixelmonmod.api.pokemon.PokemonSpecification;
import com.pixelmonmod.api.pokemon.PokemonSpecificationProxy;
import com.pixelmonmod.pixelmon.api.pokemon.Nature;
import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.pokemon.PokemonFactory;
import com.pixelmonmod.pixelmon.api.pokemon.ability.AbilityRegistry;
import com.pixelmonmod.pixelmon.api.pokemon.species.Species;
import com.pixelmonmod.pixelmon.api.pokemon.species.stat.ImmutableBattleStats;
import com.pixelmonmod.pixelmon.api.pokemon.stats.BattleStatsType;
import com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies;
import com.rarecandy.rtourna.config.ConfigManager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public enum PokemonTier {
    COMMON(Items.WHITE_STAINED_GLASS_PANE),
    UNCOMMON(Items.LIME_STAINED_GLASS_PANE),
    RARE(Items.LIGHT_BLUE_STAINED_GLASS_PANE),
    EPIC(Items.PURPLE_STAINED_GLASS_PANE),
    LEGENDARY(Items.YELLOW_STAINED_GLASS_PANE),
    MYTHIC(Items.PINK_STAINED_GLASS_PANE);

    private final Item glassPane;
    private static final Random RANDOM = new Random();
    private static final Map<PokemonTier, List<Species>> CACHED_POOLS = new HashMap<>();

    PokemonTier(Item glassPane) {
        this.glassPane = glassPane;
    }

    public Item getGlassPane() {
        return glassPane;
    }

    public Pokemon generate() {
        if (CACHED_POOLS.isEmpty()) {
            buildCache();
        }

        List<Species> pool = CACHED_POOLS.getOrDefault(this, new ArrayList<>());
        if (pool.isEmpty()) {
            return PokemonFactory.create(PixelmonSpecies.MAGIKARP.getValueUnsafe());
        }

        Species chosen = pool.get(RANDOM.nextInt(pool.size()));
        String speciesName = chosen.getName();

        StringBuilder specBuilder = new StringBuilder(speciesName);
        Map<String, ConfigManager.PokemonLoadout> tierMap = ConfigManager.tierLoadouts.get(this.name().toLowerCase());
        ConfigManager.PokemonLoadout loadout = tierMap != null ? tierMap.get(speciesName) : null;

        if (loadout != null) {
            if (loadout.nature != null && !loadout.nature.isEmpty()) {
                specBuilder.append(" nature:").append(loadout.nature.toLowerCase().replace(" ", ""));
            }
            if (loadout.moves != null) {
                for (int i = 0; i < loadout.moves.size() && i < 4; i++) {
                    String cleanMove = loadout.moves.get(i).toLowerCase().replace(" ", "_");
                    specBuilder.append(" move").append(i + 1).append(":").append(cleanMove);
                }
            }
        }

        Pokemon pokemon = null;
        try {
            ParseAttempt<PokemonSpecification> attempt = PokemonSpecificationProxy.create(specBuilder.toString());
            if (attempt != null && attempt.get() != null) {
                pokemon = attempt.get().create();
            }
        } catch (Exception ignored) {
        }

        if (pokemon == null) {
            pokemon = PokemonFactory.create(chosen);
        }

        pokemon.setForm(chosen.getDefaultForm());
        pokemon.setHeldItem(net.minecraft.world.item.ItemStack.EMPTY);

        if (this == LEGENDARY || this == MYTHIC) {
            if (RANDOM.nextInt(ConfigManager.shinyChance) == 0) {
                pokemon.setShiny(true);
            }
        }

        if (this == MYTHIC) {
            List<BattleStatsType> stats = Arrays.asList(
                    BattleStatsType.HP,
                    BattleStatsType.ATTACK,
                    BattleStatsType.DEFENSE,
                    BattleStatsType.SPECIAL_ATTACK,
                    BattleStatsType.SPECIAL_DEFENSE,
                    BattleStatsType.SPEED
            );
            Collections.shuffle(stats, RANDOM);
            pokemon.getIVs().setStat(stats.get(0), 31);
            pokemon.getIVs().setStat(stats.get(1), 31);
            pokemon.getIVs().setStat(stats.get(2), 31);
        }

        if (loadout != null) {
            if (loadout.ability != null && !loadout.ability.isEmpty()) {
                String cleanAbilityKey = loadout.ability.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
                AbilityRegistry.getAbility(cleanAbilityKey).ifPresent(pokemon::setAbility);
            }

            if (loadout.nature != null && !loadout.nature.isEmpty()) {
                try {
                    pokemon.setNature(Nature.valueOf(loadout.nature.toUpperCase().replace(" ", "")));
                } catch (Exception ignored) {
                }
            }

            if (loadout.ivs != null) {
                for (Map.Entry<String, Integer> entry : loadout.ivs.entrySet()) {
                    BattleStatsType type = parseStatType(entry.getKey());
                    if (type != null) {
                        pokemon.getIVs().setStat(type, entry.getValue());
                    }
                }
            }

            if (loadout.evs != null) {
                for (Map.Entry<String, Integer> entry : loadout.evs.entrySet()) {
                    BattleStatsType type = parseStatType(entry.getKey());
                    if (type != null) {
                        pokemon.getEVs().setStat(type, entry.getValue());
                    }
                }
            }

            if (loadout.heldItem != null && !loadout.heldItem.isEmpty()) {
                try {
                    net.minecraft.resources.ResourceLocation res = net.minecraft.resources.ResourceLocation.tryParse(loadout.heldItem);
                    if (res != null) {
                        Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(res);
                        if (item != Items.AIR) {
                            pokemon.setHeldItem(new net.minecraft.world.item.ItemStack(item));
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }

        return pokemon;
    }

    private BattleStatsType parseStatType(String key) {
        String k = key.toLowerCase().replace("_", "").replace(" ", "");
        if (k.equals("hp")) return BattleStatsType.HP;
        if (k.equals("attack") || k.equals("atk")) return BattleStatsType.ATTACK;
        if (k.equals("defense") || k.equals("def")) return BattleStatsType.DEFENSE;
        if (k.equals("spatk") || k.equals("specialattack") || k.equals("spa")) return BattleStatsType.SPECIAL_ATTACK;
        if (k.equals("spdef") || k.equals("specialdefense") || k.equals("spd")) return BattleStatsType.SPECIAL_DEFENSE;
        if (k.equals("speed") || k.equals("spe")) return BattleStatsType.SPEED;
        return null;
    }

    private static void buildCache() {
        for (PokemonTier tier : values()) {
            CACHED_POOLS.put(tier, new ArrayList<>());
        }
        for (Species species : PixelmonSpecies.getAll()) {
            if (species == null || species.getDex() <= 0 || species.getName().toLowerCase().contains("missingno")) {
                continue;
            }
            for (PokemonTier tier : values()) {
                if (tier.matchesTier(species)) {
                    CACHED_POOLS.get(tier).add(species);
                    break;
                }
            }
        }
    }

    private boolean matchesTier(Species species) {
        if (species.getDefaultForm() == null || !species.getDefaultForm().getEvolutions().isEmpty()) {
            return false;
        }

        ImmutableBattleStats stats = species.getDefaultForm().getBattleStats();
        if (stats == null) return false;

        int bst = 0;
        bst += stats.getStat(BattleStatsType.HP);
        bst += stats.getStat(BattleStatsType.ATTACK);
        bst += stats.getStat(BattleStatsType.DEFENSE);
        bst += stats.getStat(BattleStatsType.SPECIAL_ATTACK);
        bst += stats.getStat(BattleStatsType.SPECIAL_DEFENSE);
        bst += stats.getStat(BattleStatsType.SPEED);

        if (this == COMMON) return bst < 300;
        if (this == UNCOMMON) return bst >= 300 && bst < 400;
        if (this == RARE) return bst >= 400 && bst < 500;
        if (this == EPIC) return bst >= 500 && bst < 570;
        if (this == LEGENDARY) return bst >= 570 && bst < 600;
        if (this == MYTHIC) return bst >= 600;

        return false;
    }
}