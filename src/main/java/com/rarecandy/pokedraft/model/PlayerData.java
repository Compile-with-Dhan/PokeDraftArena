package com.rarecandy.pokedraft.model;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class PlayerData {
    private final UUID playerUUID;
    private final String playerName;
    private final String betTier;
    private final Map<Integer, Pokemon> lockedPokemon;
    private final Map<Integer, Integer> spinTicks;
    private final Map<Integer, PokemonTier> slotTiers;

    private BlockPos originalPos;
    private String originalDimension;
    private CompoundTag originalParty;
    private ListTag originalInventory;
    private String ipAddress = "";
    private int remainingRerollTokens = 0;
    private final Pokemon[] originalPartyMemory = new Pokemon[6];

    public PlayerData(UUID playerUUID, String playerName, String betTier) {
        this.playerUUID = playerUUID;
        this.playerName = playerName;
        this.betTier = betTier;
        this.lockedPokemon = new HashMap<>();
        this.spinTicks = new HashMap<>();
        this.slotTiers = new HashMap<>();
    }

    public UUID getPlayerUUID() { return playerUUID; }
    public String getPlayerName() { return playerName; }
    public String getBetTier() { return betTier; }
    public Map<Integer, Pokemon> getLockedPokemon() { return lockedPokemon; }
    public Map<Integer, Integer> getSpinTicks() { return spinTicks; }
    public Map<Integer, PokemonTier> getSlotTiers() { return slotTiers; }

    public BlockPos getOriginalPos() { return originalPos; }
    public void setOriginalPos(BlockPos originalPos) { this.originalPos = originalPos; }

    public String getOriginalDimension() { return originalDimension; }
    public void setOriginalDimension(String originalDimension) { this.originalDimension = originalDimension; }

    public CompoundTag getOriginalParty() { return originalParty; }
    public void setOriginalParty(CompoundTag originalParty) { this.originalParty = originalParty; }

    public ListTag getOriginalInventory() { return originalInventory; }
    public void setOriginalInventory(ListTag originalInventory) { this.originalInventory = originalInventory; }

    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress != null ? ipAddress : ""; }

    public int getRemainingRerollTokens() { return remainingRerollTokens; }
    public void setRemainingRerollTokens(int remainingRerollTokens) { this.remainingRerollTokens = Math.max(0, remainingRerollTokens); }
    public boolean consumeRerollToken() {
        if (remainingRerollTokens <= 0) {
            return false;
        }
        remainingRerollTokens--;
        return true;
    }

    public Pokemon[] getOriginalPartyMemory() { return originalPartyMemory; }
}