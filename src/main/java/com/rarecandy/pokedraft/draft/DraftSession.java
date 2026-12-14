package com.rarecandy.pokedraft.draft;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class DraftSession {
    private final UUID playerId;
    private int currentSlot;
    private final DraftedSlot[] roster;
    private List<DraftOption> currentChoices;
    private int remainingTicks;
    private boolean completed;
    private int leadSlot;
    private int activeRerollTargetSlot;

    public DraftSession(UUID playerId, int remainingTicks) {
        this.playerId = playerId;
        this.currentSlot = 0;
        this.roster = new DraftedSlot[6];
        this.currentChoices = new ArrayList<>();
        this.remainingTicks = remainingTicks;
        this.completed = false;
        this.leadSlot = 0;
        this.activeRerollTargetSlot = -1;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public int getCurrentSlot() {
        return currentSlot;
    }

    public void setCurrentSlot(int currentSlot) {
        this.currentSlot = currentSlot;
    }

    public DraftedSlot[] getRoster() {
        return roster;
    }

    public List<DraftOption> getCurrentChoices() {
        return currentChoices;
    }

    public void setCurrentChoices(List<DraftOption> currentChoices) {
        this.currentChoices = currentChoices != null ? new ArrayList<>(currentChoices) : new ArrayList<>();
    }

    public int getRemainingTicks() {
        return remainingTicks;
    }

    public void setRemainingTicks(int remainingTicks) {
        this.remainingTicks = remainingTicks;
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public int getLeadSlot() {
        return leadSlot;
    }

    public void setLeadSlot(int leadSlot) {
        this.leadSlot = leadSlot;
    }

    public int getActiveRerollTargetSlot() {
        return activeRerollTargetSlot;
    }

    public void setActiveRerollTargetSlot(int activeRerollTargetSlot) {
        this.activeRerollTargetSlot = activeRerollTargetSlot;
    }

    public boolean isRerollActive() {
        return completed && activeRerollTargetSlot >= 0 && activeRerollTargetSlot < 6;
    }
}
