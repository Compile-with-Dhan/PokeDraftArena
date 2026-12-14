package com.rarecandy.pokedraft.gui.studio;

import com.rarecandy.pokedraft.compat.PixelmonCompat;
import com.rarecandy.pokedraft.config.ConfigManager;
import com.rarecandy.pokedraft.config.LoadoutRepository;
import com.rarecandy.pokedraft.draft.DraftTier;
import com.rarecandy.pokedraft.gui.GuiThemeConfig;
import com.rarecandy.pokedraft.gui.SafeContainerMenu;
import com.rarecandy.pokedraft.gui.StudioChatInputManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class StudioSetInspectorMenu {

    public static final class InspectorContext {
        public DraftTier originalTier;
        public DraftTier targetTier;
        public String originalKey;
        public final String originalSpecies;
        public final int originalIndex;
        public final LoadoutRepository.LoadoutEntry working;
        public final String[] moveSlots = {"", "", "", ""};

        public InspectorContext(
                DraftTier originalTier,
                int originalIndex,
                String originalKey,
                LoadoutRepository.LoadoutEntry source
        ) {
            this.originalTier = originalTier != null ? originalTier : DraftTier.IRON;
            this.targetTier = this.originalTier;
            this.originalIndex = originalIndex;
            this.originalKey = originalKey;
            this.working = source != null ? source.copy() : new LoadoutRepository.LoadoutEntry();
            this.working.normalize(originalKey);
            this.originalSpecies = this.working.species;
            loadMoveArray();
        }

        private void loadMoveArray() {
            Arrays.fill(moveSlots, "");
            if (working.moves != null) {
                for (int i = 0; i < Math.min(4, working.moves.size()); i++) {
                    String m = working.moves.get(i);
                    moveSlots[i] = m != null ? m.trim() : "";
                }
            }
            syncMovesToWorking();
        }

        public void setMoveSlot(int index, String moveName) {
            if (index < 0 || index >= 4) {
                return;
            }
            moveSlots[index] = moveName == null ? "" : moveName.trim();
            syncMovesToWorking();
        }

        public void syncMovesToWorking() {
            List<String> compacted = new ArrayList<>(4);
            for (String m : moveSlots) {
                if (m != null && !m.trim().isEmpty()) {
                    compacted.add(m.trim());
                }
            }
            working.moves = compacted;
        }
    }

    private record EvPreset(String label, int hp, int atk, int def, int spa, int spd, int spe) {
        Map<String, Integer> toMap() {
            Map<String, Integer> map = new LinkedHashMap<>();
            map.put("hp", hp);
            map.put("attack", atk);
            map.put("defense", def);
            map.put("spatk", spa);
            map.put("spdef", spd);
            map.put("speed", spe);
            return map;
        }
    }

    private record IvPreset(String label, int hp, int atk, int def, int spa, int spd, int spe) {
        Map<String, Integer> toMap() {
            Map<String, Integer> map = new LinkedHashMap<>();
            map.put("hp", hp);
            map.put("attack", atk);
            map.put("defense", def);
            map.put("spatk", spa);
            map.put("spdef", spd);
            map.put("speed", spe);
            return map;
        }
    }

    private static final List<EvPreset> EV_PRESETS = List.of(
            new EvPreset("252 Atk / 252 Spe / 4 HP", 4, 252, 0, 0, 0, 252),
            new EvPreset("252 SpA / 252 Spe / 4 HP", 4, 0, 0, 252, 0, 252),
            new EvPreset("252 HP / 252 Def / 4 SpD", 252, 0, 252, 0, 4, 0),
            new EvPreset("252 HP / 252 SpD / 4 Def", 252, 0, 4, 0, 252, 0),
            new EvPreset("252 HP / 252 Atk / 4 Def", 252, 252, 4, 0, 0, 0),
            new EvPreset("252 HP / 252 SpA / 4 SpD", 252, 0, 0, 252, 4, 0),
            new EvPreset("252 HP / 4 Def / 252 Spe", 252, 0, 4, 0, 0, 252),
            new EvPreset("Balanced 84 All", 84, 84, 84, 84, 84, 84)
    );

    private static final List<IvPreset> IV_PRESETS = List.of(
            new IvPreset("31 All (6IV)", 31, 31, 31, 31, 31, 31),
            new IvPreset("0 Atk (Special)", 31, 0, 31, 31, 31, 31),
            new IvPreset("0 Spe (Trick Room)", 31, 31, 31, 31, 31, 0),
            new IvPreset("0 Atk / 0 Spe", 31, 0, 31, 31, 31, 0)
    );

    private static final int SLOT_BACK = 0;
    private static final int SLOT_SPECIES_SUMMARY = 2;
    private static final int SLOT_WEIGHT = 8;
    private static final int SLOT_SPRITE = 10;
    private static final int[] MOVE_SLOTS = {13, 14, 15, 16};
    private static final int SLOT_ABILITY = 22;
    private static final int SLOT_NATURE = 23;
    private static final int SLOT_HELD_ITEM = 24;
    private static final int SLOT_FORM_SHINY = 25;
    private static final int SLOT_TARGET_TIER = 28;
    private static final int SLOT_EVS = 31;
    private static final int SLOT_IVS = 32;
    private static final int SLOT_CAPTAIN_TOGGLE = 33;
    private static final int SLOT_VALIDATOR = 34;
    private static final int SLOT_CLONE = 46;
    private static final int[] SAVE_SLOTS = {48, 49, 50};
    private static final int SLOT_DELETE = 52;

    private StudioSetInspectorMenu() {
    }

    public static void open(
            ServerPlayer player,
            DraftTier tier,
            int entryIndex,
            String entryKey,
            LoadoutRepository.LoadoutEntry source
    ) {
        if (player == null || source == null) {
            return;
        }
        InspectorContext ctx = new InspectorContext(tier, entryIndex, entryKey, source);
        reopen(player, ctx);
    }

    public static void reopen(ServerPlayer player, InspectorContext ctx) {
        if (player == null || ctx == null) {
            return;
        }
        ctx.syncMovesToWorking();
        SimpleContainer container = new SimpleContainer(54);
        render(container, ctx);

        GuiThemeConfig theme = ConfigManager.guiTheme;
        SafeContainerMenu.open(
                player,
                container,
                theme.studioInspectorTitle.resolve(theme.useResourcePack),
                (slotId, button, clickType) -> handleClick(player, container, ctx, slotId, button, clickType),
                null
        );
    }

    private static void render(SimpleContainer container, InspectorContext ctx) {
        GuiThemeConfig theme = ConfigManager.guiTheme;
        StudioUiHelper.fillBackground(container, theme);
        LoadoutRepository.LoadoutEntry entry = ctx.working;
        ctx.syncMovesToWorking();

        String tierName = GuiThemeConfig.tierDisplayName(ctx.targetTier);
        String tierColor = GuiThemeConfig.tierLegacyColor(ctx.targetTier);

        container.setItem(SLOT_BACK, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:arrow",
                "§e§lBack to Roster",
                List.of(
                        "§7Discard unsaved edits and return",
                        "§7to " + GuiThemeConfig.tierDisplayName(ctx.originalTier) + " Tier."
                ),
                false
        ));

        String formLabel = (entry.form != null && !entry.form.isEmpty()) ? entry.form : "Default";
        container.setItem(SLOT_SPECIES_SUMMARY, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:name_tag",
                "§b§lEntry: §f" + entry.species,
                List.of(
                        "§7Key: §f" + ctx.originalKey,
                        "§7Form: §b" + formLabel,
                        "§7Target Tier: " + tierColor + tierName,
                        "§7Roll Weight: §e" + String.format(Locale.ROOT, "%.0f", Math.max(1.0, entry.weight)),
                        "§7Captain-Only: " + (entry.captainOnly ? "§6Yes" : "§aNo"),
                        " ",
                        "§eLeft-Click: §7Change Pokemon species"
                ),
                false
        ));

        int weightInt = Math.max(1, (int) Math.round(entry.weight));
        container.setItem(SLOT_WEIGHT, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:gold_ingot",
                "§6§lRoll Weight: §f" + weightInt,
                List.of(
                        "§7Relative selection weight within tier.",
                        " ",
                        "§aLeft-Click: §f+1  §8| §aShift+Left: §f+5",
                        "§cRight-Click: §f-1 §8| §cShift+Right: §f-5"
                ),
                false
        ));

        int liveBst = PixelmonCompat.getSpeciesBaseStatTotal(entry.species, entry.form);
        ItemStack sprite = PixelmonCompat.createSpeciesSprite(entry.species, entry.form, entry.shiny);
        if (sprite.isEmpty()) {
            sprite = StudioUiHelper.socketItemButton(theme, "minecraft:paper", "§f" + entry.species, List.of(), false);
        }
        container.setItem(SLOT_SPRITE, theme.applyTooltip(
                sprite,
                Component.literal((entry.captainOnly ? "§6★ " : "") + tierColor + entry.species + (entry.shiny ? " §b★" : "")),
                StudioUiHelper.buildLoadoutLore(entry, ctx.targetTier, List.of("§8Live working preview (click SAVE to commit)")),
                entry.shiny || entry.captainOnly
        ));

        String rangeLabel = ConfigManager.formatTierBstRange(ctx.targetTier);
        String fitLine = liveBst <= 0
                ? "§8BST Fit: Unknown"
                : (ConfigManager.isWithinTierBstRange(ctx.targetTier, liveBst)
                        ? "§a✓ Fits " + tierName + " BST range (" + liveBst + " in " + rangeLabel + ")"
                        : "§e⚠ Outside " + tierName + " BST range (" + liveBst + " vs " + rangeLabel + ")");

        container.setItem(SLOT_TARGET_TIER, theme.buildIcon(
                theme.getTierIcon(ctx.targetTier),
                Component.literal(tierColor + "§lTarget Tier: " + tierName),
                StudioUiHelper.toComponents(List.of(
                        "§7Origin Tier: " + GuiThemeConfig.tierLegacyColor(ctx.originalTier) + GuiThemeConfig.tierDisplayName(ctx.originalTier),
                        "§7Tier BST Range: §b" + rangeLabel,
                        fitLine,
                        "§7Saves to: §fconfig/pokedraft/loadouts/" + ctx.targetTier.getKey() + ".json",
                        " ",
                        "§aLeft-Click: §7Promote tier",
                        "§cRight-Click: §7Demote tier"
                )),
                ctx.targetTier == DraftTier.APEX,
                false
        ));

        for (int m = 0; m < 4; m++) {
            String moveName = ctx.moveSlots[m];
            boolean filled = moveName != null && !moveName.isEmpty();
            container.setItem(MOVE_SLOTS[m], StudioUiHelper.socketItemButton(
                    theme,
                    filled ? "minecraft:enchanted_book" : "minecraft:gray_dye",
                    filled ? "§a§lMove #" + (m + 1) + ": §f" + moveName : "§8Empty Move Slot #" + (m + 1),
                    List.of(
                            filled ? "§7Assigned: §a" + moveName : "§7No move selected for slot " + (m + 1) + ".",
                            " ",
                            "§eLeft-Click: §7Open Move Picker",
                            "§cRight-Click: §7Clear move slot"
                    ),
                    filled
            ));
        }

        List<String> legalAbilities = PixelmonCompat.getLegalAbilities(entry.species, entry.form);
        container.setItem(SLOT_ABILITY, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:blaze_powder",
                "§d§lAbility: §f" + (entry.ability.isEmpty() ? "Default" : entry.ability),
                List.of(
                        "§7Legal Abilities (" + legalAbilities.size() + "): §b"
                                + (legalAbilities.isEmpty() ? "None" : String.join(", ", legalAbilities)),
                        " ",
                        "§eLeft-Click: §7Cycle legal abilities",
                        "§bRight-Click: §7Type custom ability"
                ),
                false
        ));

        String natureLabel = entry.nature.isEmpty() ? "Hardy" : entry.nature;
        container.setItem(SLOT_NATURE, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:compass",
                "§b§lNature: §f" + natureLabel,
                List.of(
                        "§7Effect: " + StudioNaturePickerMenu.describeModifiers(natureLabel),
                        " ",
                        "§eLeft-Click: §7Open Nature Picker"
                ),
                false
        ));

        ItemStack heldPreview = PixelmonCompat.resolveHeldItemStack(entry.heldItem);
        if (!heldPreview.isEmpty()) {
            container.setItem(SLOT_HELD_ITEM, theme.applyTooltip(
                    heldPreview,
                    Component.literal("§6§lHeld Item: §f" + heldPreview.getHoverName().getString()),
                    List.of(
                            Component.literal("§7Item ID: §e" + entry.heldItem),
                            Component.literal(" "),
                            Component.literal("§eLeft-Click: §7Open Held Item Picker"),
                            Component.literal("§cRight-Click: §7Clear held item")
                    ),
                    false
            ));
        } else {
            container.setItem(SLOT_HELD_ITEM, StudioUiHelper.socketItemButton(
                    theme,
                    "minecraft:bundle",
                    "§6§lHeld Item: §8None",
                    List.of(
                            entry.heldItem.isEmpty() ? "§7No held item assigned." : "§cUnregistered ID: §e" + entry.heldItem,
                            " ",
                            "§eLeft-Click: §7Open Held Item Picker",
                            "§cRight-Click: §7Clear held item"
                    ),
                    false
            ));
        }

        List<String> availableForms = PixelmonCompat.getAvailableForms(entry.species);
        container.setItem(SLOT_FORM_SHINY, StudioUiHelper.socketItemButton(
                theme,
                entry.shiny ? "minecraft:nether_star" : "minecraft:prismarine_crystals",
                "§d§lForm: §f" + formLabel + (entry.shiny ? " §b★ Shiny" : ""),
                List.of(
                        "§7Available Forms: §f" + Math.max(1, availableForms.size()),
                        "§7Shiny Override: " + (entry.shiny ? "§bYes ★" : "§7No"),
                        " ",
                        "§eLeft-Click: §7Cycle species forms",
                        "§bRight-Click: §7Toggle shiny"
                ),
                entry.shiny
        ));

        container.setItem(SLOT_EVS, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:feather",
                "§a§lEV Spread",
                List.of(
                        "§7Current (HP/Atk/Def/SpA/SpD/Spe):",
                        "§f" + StudioUiHelper.formatStatMap(entry.evs, 0),
                        " ",
                        "§eLeft-Click: §7Cycle competitive EV presets",
                        "§bRight-Click: §7Type custom HP/Atk/Def/SpA/SpD/Spe"
                ),
                false
        ));

        container.setItem(SLOT_IVS, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:diamond",
                "§b§lIV Spread",
                List.of(
                        "§7Current (HP/Atk/Def/SpA/SpD/Spe):",
                        "§f" + StudioUiHelper.formatStatMap(entry.ivs, 31),
                        " ",
                        "§eLeft-Click: §7Cycle IV presets",
                        "§bRight-Click: §7Type custom HP/Atk/Def/SpA/SpD/Spe"
                ),
                false
        ));

        container.setItem(SLOT_CAPTAIN_TOGGLE, StudioUiHelper.socketItemButton(
                theme,
                entry.captainOnly ? "minecraft:golden_apple" : "minecraft:apple",
                entry.captainOnly ? "§6§lCaptain-Only: YES" : "§a§lCaptain-Only: NO",
                List.of(
                        "§7Marks this set as exclusive to",
                        "§7Captain Pack drafting slots.",
                        " ",
                        "§eClick to toggle"
                ),
                entry.captainOnly
        ));

        container.setItem(SLOT_VALIDATOR, StudioUiHelper.socketItemButton(
                theme,
                "minecraft:anvil",
                "§e§lLive Build Validator",
                List.of(
                        "§7Dry-runs building this Pokemon in memory",
                        "§7and checks species, ability, item, and moves.",
                        " ",
                        "§eClick to validate set"
                ),
                false
        ));

        container.setItem(SLOT_CLONE, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:writable_book",
                "§b§lClone Entry",
                List.of(
                        "§7Duplicates this working set into",
                        tierColor + tierName + " Tier §7and opens the copy."
                ),
                false
        ));

        ItemStack saveIcon = theme.buildIcon(
                new GuiThemeConfig.IconSpec("minecraft:emerald_block", 9000, true),
                Component.literal("§a§lSAVE SET"),
                List.of(
                        Component.literal("§7Commits edits to §f" + tierName + " Tier§7,"),
                        Component.literal("§7rebuilds draft pools, and returns to roster.")
                ),
                true,
                true
        );
        for (int saveSlot : SAVE_SLOTS) {
            container.setItem(saveSlot, saveIcon.copy());
        }

        container.setItem(SLOT_DELETE, StudioUiHelper.cabinetBevelButton(
                theme,
                "minecraft:barrier",
                "§c§lDELETE SET",
                List.of(
                        "§7Permanently removes §f" + ctx.originalKey,
                        "§7from " + GuiThemeConfig.tierDisplayName(ctx.originalTier) + " Tier.",
                        " ",
                        "§cShift+Click to confirm deletion"
                ),
                false
        ));
    }

    private static void handleClick(
            ServerPlayer player,
            SimpleContainer container,
            InspectorContext ctx,
            int slotId,
            int button,
            ClickType clickType
    ) {
        if (slotId == SLOT_BACK) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioTierBrowserMenu.openPreservingState(player, ctx.originalTier, ctx.originalKey));
            return;
        }

        if (slotId == SLOT_SPECIES_SUMMARY) {
            StudioUiHelper.playClick(player);
            StudioChatInputManager.requestInput(
                    player,
                    "Enter new Pixelmon species name (current: " + ctx.working.species + "):",
                    input -> {
                        if (!PixelmonCompat.isValidSpecies(input)) {
                            StudioUiHelper.playError(player);
                            player.sendSystemMessage(Component.literal("§c[Draft Studio] Unknown Pixelmon species: \"" + input + "\"."));
                            StudioUiHelper.switchTo(player, () -> reopen(player, ctx));
                            return;
                        }
                        String canonical = PixelmonCompat.resolveSpecies(input).map(s -> s.getName()).orElse(input.trim());
                        if (!canonical.equalsIgnoreCase(ctx.working.species)) {
                            ctx.working.species = canonical;
                            ctx.working.form = "";
                            List<String> abilities = PixelmonCompat.getLegalAbilities(canonical, "");
                            if (!abilities.isEmpty()) {
                                ctx.working.ability = abilities.get(0);
                            }
                        }
                        StudioUiHelper.playConfirm(player);
                        StudioUiHelper.switchTo(player, () -> reopen(player, ctx));
                    },
                    () -> StudioUiHelper.switchTo(player, () -> reopen(player, ctx))
            );
            return;
        }

        if (slotId == SLOT_WEIGHT) {
            boolean shift = clickType == ClickType.QUICK_MOVE;
            int step = shift ? 5 : 1;
            int delta = button == 1 ? -step : step;
            int current = Math.max(1, (int) Math.round(ctx.working.weight));
            ctx.working.weight = Math.max(1, current + delta);
            StudioUiHelper.playClick(player);
            reRender(player, container, ctx);
            return;
        }

        if (slotId == SLOT_TARGET_TIER) {
            DraftTier[] tiers = DraftTier.values();
            int curIdx = ctx.targetTier.ordinal();
            int nextIdx = button == 1
                    ? (curIdx - 1 + tiers.length) % tiers.length
                    : (curIdx + 1) % tiers.length;
            ctx.targetTier = tiers[nextIdx];
            StudioUiHelper.playClick(player);
            reRender(player, container, ctx);
            return;
        }

        for (int m = 0; m < MOVE_SLOTS.length; m++) {
            if (slotId == MOVE_SLOTS[m]) {
                if (button == 1) {
                    ctx.setMoveSlot(m, "");
                    StudioUiHelper.playConfirm(player);
                    reRender(player, container, ctx);
                } else {
                    int moveSlotIdx = m;
                    StudioUiHelper.playClick(player);
                    StudioUiHelper.switchTo(player, () -> StudioMovePickerMenu.open(player, ctx, moveSlotIdx));
                }
                return;
            }
        }

        if (slotId == SLOT_ABILITY) {
            if (button == 1) {
                StudioUiHelper.playClick(player);
                StudioChatInputManager.requestInput(
                        player,
                        "Enter ability name for " + ctx.working.species + ":",
                        input -> {
                            ctx.working.ability = input.trim();
                            StudioUiHelper.playConfirm(player);
                            StudioUiHelper.switchTo(player, () -> reopen(player, ctx));
                        },
                        () -> StudioUiHelper.switchTo(player, () -> reopen(player, ctx))
                );
            } else {
                List<String> abilities = PixelmonCompat.getLegalAbilities(ctx.working.species, ctx.working.form);
                if (!abilities.isEmpty()) {
                    int idx = indexIgnoreCase(abilities, ctx.working.ability);
                    ctx.working.ability = abilities.get((idx + 1) % abilities.size());
                    StudioUiHelper.playClick(player);
                    reRender(player, container, ctx);
                } else {
                    StudioUiHelper.playError(player);
                }
            }
            return;
        }

        if (slotId == SLOT_NATURE) {
            StudioUiHelper.playClick(player);
            StudioUiHelper.switchTo(player, () -> StudioNaturePickerMenu.open(player, ctx));
            return;
        }

        if (slotId == SLOT_HELD_ITEM) {
            if (button == 1) {
                ctx.working.heldItem = "";
                StudioUiHelper.playConfirm(player);
                reRender(player, container, ctx);
            } else {
                StudioUiHelper.playClick(player);
                StudioUiHelper.switchTo(player, () -> StudioHeldItemPickerMenu.open(player, ctx));
            }
            return;
        }

        if (slotId == SLOT_FORM_SHINY) {
            if (button == 1) {
                ctx.working.shiny = !ctx.working.shiny;
                StudioUiHelper.playClick(player);
                reRender(player, container, ctx);
            } else {
                List<String> forms = new ArrayList<>();
                forms.add("");
                for (String f : PixelmonCompat.getAvailableForms(ctx.working.species)) {
                    if (!f.equalsIgnoreCase("none") && !f.equalsIgnoreCase("default") && !containsIgnoreCase(forms, f)) {
                        forms.add(f);
                    }
                }
                int idx = indexIgnoreCase(forms, ctx.working.form);
                ctx.working.form = forms.get((idx + 1) % forms.size());
                List<String> formAbilities = PixelmonCompat.getLegalAbilities(ctx.working.species, ctx.working.form);
                if (!formAbilities.isEmpty() && indexIgnoreCase(formAbilities, ctx.working.ability) < 0) {
                    ctx.working.ability = formAbilities.get(0);
                }
                StudioUiHelper.playClick(player);
                reRender(player, container, ctx);
            }
            return;
        }

        if (slotId == SLOT_EVS) {
            if (button == 1) {
                StudioUiHelper.playClick(player);
                StudioChatInputManager.requestInput(
                        player,
                        "Enter EVs as HP/Atk/Def/SpA/SpD/Spe (each 0-252, total <= 510):",
                        input -> {
                            Map<String, Integer> parsed = parseSixStatInput(input, 252, 510);
                            if (parsed == null) {
                                StudioUiHelper.playError(player);
                                player.sendSystemMessage(Component.literal("§c[Draft Studio] Invalid EV spread. Format: HP/Atk/Def/SpA/SpD/Spe (0-252 each, sum <= 510)."));
                            } else {
                                ctx.working.evs = parsed;
                                StudioUiHelper.playSuccess(player);
                            }
                            StudioUiHelper.switchTo(player, () -> reopen(player, ctx));
                        },
                        () -> StudioUiHelper.switchTo(player, () -> reopen(player, ctx))
                );
            } else {
                int currentIdx = findMatchingEvPreset(ctx.working.evs);
                EvPreset next = EV_PRESETS.get((currentIdx + 1) % EV_PRESETS.size());
                ctx.working.evs = next.toMap();
                StudioUiHelper.playClick(player);
                reRender(player, container, ctx);
            }
            return;
        }

        if (slotId == SLOT_IVS) {
            if (button == 1) {
                StudioUiHelper.playClick(player);
                StudioChatInputManager.requestInput(
                        player,
                        "Enter IVs as HP/Atk/Def/SpA/SpD/Spe (each 0-31):",
                        input -> {
                            Map<String, Integer> parsed = parseSixStatInput(input, 31, 186);
                            if (parsed == null) {
                                StudioUiHelper.playError(player);
                                player.sendSystemMessage(Component.literal("§c[Draft Studio] Invalid IV spread. Format: HP/Atk/Def/SpA/SpD/Spe (0-31 each)."));
                            } else {
                                ctx.working.ivs = parsed;
                                StudioUiHelper.playSuccess(player);
                            }
                            StudioUiHelper.switchTo(player, () -> reopen(player, ctx));
                        },
                        () -> StudioUiHelper.switchTo(player, () -> reopen(player, ctx))
                );
            } else {
                int currentIdx = findMatchingIvPreset(ctx.working.ivs);
                IvPreset next = IV_PRESETS.get((currentIdx + 1) % IV_PRESETS.size());
                ctx.working.ivs = next.toMap();
                StudioUiHelper.playClick(player);
                reRender(player, container, ctx);
            }
            return;
        }

        if (slotId == SLOT_CAPTAIN_TOGGLE) {
            ctx.working.captainOnly = !ctx.working.captainOnly;
            StudioUiHelper.playClick(player);
            reRender(player, container, ctx);
            return;
        }

        if (slotId == SLOT_VALIDATOR) {
            ctx.syncMovesToWorking();
            List<String> results = PixelmonCompat.validateLoadoutDryRun(ctx.working, ctx.targetTier);
            player.sendSystemMessage(Component.literal("§6[Draft Studio] Dry-Run Build Check (" + ctx.working.species + "):"));
            for (String line : results) {
                player.sendSystemMessage(Component.literal("§7  " + line));
            }
            StudioUiHelper.playConfirm(player);
            return;
        }

        if (slotId == SLOT_CLONE) {
            ctx.syncMovesToWorking();
            LoadoutRepository repo = LoadoutRepository.getDefault();
            String baseClone = ctx.originalKey + "_copy";
            Map<String, LoadoutRepository.LoadoutEntry> existing = repo.getEntries(ctx.targetTier);
            String uniqueKey = nextUniqueKey(existing, baseClone);
            String savedCloneKey = repo.putEntry(ctx.targetTier, uniqueKey, ctx.working);
            StudioUiHelper.playConfirm(player);
            player.sendSystemMessage(Component.literal("§b[Draft Studio] Cloned set as §f" + savedCloneKey
                    + " §bin " + GuiThemeConfig.tierDisplayName(ctx.targetTier) + " Tier."));
            LoadoutRepository.LoadoutEntry clonedCopy = repo.getEntry(ctx.targetTier, savedCloneKey).orElse(ctx.working.copy());
            StudioUiHelper.switchTo(player, () -> open(player, ctx.targetTier, 0, savedCloneKey, clonedCopy));
            return;
        }

        for (int saveSlot : SAVE_SLOTS) {
            if (slotId == saveSlot) {
                commitSave(player, ctx);
                return;
            }
        }

        if (slotId == SLOT_DELETE) {
            if (clickType == ClickType.QUICK_MOVE) {
                LoadoutRepository.getDefault().deleteEntry(ctx.originalTier, ctx.originalKey);
                StudioUiHelper.playConfirm(player);
                player.sendSystemMessage(Component.literal("§c[Draft Studio] Deleted §e" + ctx.originalKey
                        + " §cfrom " + GuiThemeConfig.tierDisplayName(ctx.originalTier) + " Tier."));
                StudioUiHelper.switchTo(player, () -> StudioTierBrowserMenu.openPreservingState(player, ctx.originalTier, null));
            } else {
                StudioUiHelper.playError(player);
                player.sendSystemMessage(Component.literal("§c[Draft Studio] Shift+Click DELETE SET to confirm deletion."));
            }
        }
    }

    private static void commitSave(ServerPlayer player, InspectorContext ctx) {
        ctx.syncMovesToWorking();
        LoadoutRepository repo = LoadoutRepository.getDefault();

        String desiredKey = ctx.originalKey;
        if (ctx.originalKey != null
                && ctx.originalSpecies != null
                && ctx.originalKey.equalsIgnoreCase(ctx.originalSpecies)
                && !ctx.working.species.equalsIgnoreCase(ctx.originalSpecies)
                && repo.findKey(ctx.targetTier, ctx.working.species) == null) {
            desiredKey = ctx.working.species;
        }

        boolean keyChanged = ctx.originalKey != null && !ctx.originalKey.equalsIgnoreCase(desiredKey);
        boolean tierChanged = ctx.originalTier != ctx.targetTier;
        if ((tierChanged || keyChanged) && ctx.originalKey != null) {
            repo.deleteEntry(ctx.originalTier, ctx.originalKey);
        }

        String savedKey = repo.putEntry(ctx.targetTier, desiredKey, ctx.working);
        StudioUiHelper.playSuccess(player);
        player.sendSystemMessage(Component.literal("§a[Draft Studio] Saved §e" + savedKey
                + " §ato §f" + GuiThemeConfig.tierDisplayName(ctx.targetTier) + " Tier."));
        StudioUiHelper.switchTo(player, () -> StudioTierBrowserMenu.openPreservingState(player, ctx.targetTier, savedKey));
    }

    private static void reRender(ServerPlayer player, SimpleContainer container, InspectorContext ctx) {
        render(container, ctx);
        SafeContainerMenu.refresh(player);
    }

    private static String nextUniqueKey(Map<String, LoadoutRepository.LoadoutEntry> map, String base) {
        if (!containsKeyIgnoreCase(map, base)) {
            return base;
        }
        int suffix = 2;
        while (containsKeyIgnoreCase(map, base + "_" + suffix)) {
            suffix++;
        }
        return base + "_" + suffix;
    }

    private static boolean containsKeyIgnoreCase(Map<String, ?> map, String key) {
        for (String existing : map.keySet()) {
            if (existing.equalsIgnoreCase(key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsIgnoreCase(List<String> list, String value) {
        return indexIgnoreCase(list, value) >= 0;
    }

    private static int indexIgnoreCase(List<String> list, String value) {
        if (list == null || value == null) {
            return -1;
        }
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) != null && list.get(i).equalsIgnoreCase(value)) {
                return i;
            }
        }
        return -1;
    }

    private static int findMatchingEvPreset(Map<String, Integer> evs) {
        String current = StudioUiHelper.formatStatMap(evs, 0);
        for (int i = 0; i < EV_PRESETS.size(); i++) {
            EvPreset p = EV_PRESETS.get(i);
            String target = p.hp() + "/" + p.atk() + "/" + p.def() + "/" + p.spa() + "/" + p.spd() + "/" + p.spe();
            if (current.equals(target)) {
                return i;
            }
        }
        return -1;
    }

    private static int findMatchingIvPreset(Map<String, Integer> ivs) {
        String current = StudioUiHelper.formatStatMap(ivs, 31);
        for (int i = 0; i < IV_PRESETS.size(); i++) {
            IvPreset p = IV_PRESETS.get(i);
            String target = p.hp() + "/" + p.atk() + "/" + p.def() + "/" + p.spa() + "/" + p.spd() + "/" + p.spe();
            if (current.equals(target)) {
                return i;
            }
        }
        return -1;
    }

    public static Map<String, Integer> parseSixStatInput(String raw, int maxEach, int maxTotal) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String[] parts = raw.trim().split("[,/\\s]+");
        if (parts.length != 6) {
            return null;
        }
        String[] keys = {"hp", "attack", "defense", "spatk", "spdef", "speed"};
        Map<String, Integer> result = new LinkedHashMap<>();
        int sum = 0;
        for (int i = 0; i < 6; i++) {
            try {
                int val = Integer.parseInt(parts[i].trim());
                if (val < 0 || val > maxEach) {
                    return null;
                }
                sum += val;
                result.put(keys[i], val);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (sum > maxTotal) {
            return null;
        }
        return result;
    }
}
