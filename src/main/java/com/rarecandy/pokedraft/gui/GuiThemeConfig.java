package com.rarecandy.pokedraft.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.rarecandy.pokedraft.draft.DraftTier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GuiThemeConfig {
    private static final ResourceLocation GUI_FONT = ResourceLocation.fromNamespaceAndPath("pokedraft", "gui");

    public boolean useResourcePack = false;
    public int packOpeningTicks = 42;

    public MenuTitleConfig lobby = new MenuTitleConfig("§6§lPokeDraft §8| §fLobby", "\uF830\uE001");
    public MenuTitleConfig draftBoard = new MenuTitleConfig("§6§lPokeDraft §8| §fDraft Board", "\uF830\uE002");
    public MenuTitleConfig packSelection = new MenuTitleConfig("§6§lPokeDraft §8| §fPack Selection", "\uF830\uE003");
    public MenuTitleConfig teamPreview = new MenuTitleConfig("§6§lPokeDraft §8| §fTeam Preview", "\uF830\uE004");
    public MenuTitleConfig packOpening = new MenuTitleConfig("§6§lPokeDraft §8| §fOpening Pack...", "\uF830\uE005");
    public MenuTitleConfig studioHubTitle = new MenuTitleConfig("Draft Studio | Hub", "\uF830\uE006");
    public MenuTitleConfig studioBrowserTitle = new MenuTitleConfig("Draft Studio | Roster", "\uF830\uE007");
    public MenuTitleConfig studioInspectorTitle = new MenuTitleConfig("Draft Studio | Editor", "\uF830\uE008");
    public MenuTitleConfig tacticalTeamTitle = new MenuTitleConfig("PokeDraft | Your Squad", "\uF830\uE009");

    public Map<String, IconSpec> tierIcons = createDefaultTierIcons();
    public Map<String, String> tierGlassPanes = createDefaultTierGlassPanes();

    public IconSpec invisibleHitbox = new IconSpec("minecraft:paper", 9000, false);
    public IconSpec chemistryBoostCrest = new IconSpec("minecraft:prismarine_shard", 9006, true);
    public IconSpec chemistryCore = new IconSpec("minecraft:beacon", 9007, true);
    public IconSpec captainCapsule = new IconSpec("pixelmon:master_ball", 9008, true);
    public IconSpec activeStandardCapsule = new IconSpec("pixelmon:ultra_ball", 9009, false);
    public IconSpec lockedCapsule = new IconSpec("pixelmon:premier_ball", 9010, false);
    public IconSpec leadCrown = new IconSpec("minecraft:golden_helmet", 9011, true);
    public IconSpec bronzeCup = new IconSpec("minecraft:copper_ingot", 9012, false);
    public IconSpec silverCup = new IconSpec("minecraft:iron_ingot", 9013, false);
    public IconSpec grandMasters = new IconSpec("minecraft:gold_ingot", 9014, true);
    public IconSpec boosterPack = new IconSpec("minecraft:bundle", 9015, true);

    public IconSpec lockTeamReady = new IconSpec("minecraft:lime_concrete", 9000, true);
    public IconSpec lockTeamWaiting = new IconSpec("minecraft:gray_concrete", 9000, false);
    public IconSpec leaveQueue = new IconSpec("minecraft:barrier", 9000, false);
    public IconSpec divider = new IconSpec("minecraft:black_stained_glass_pane", 9000, false);
    public IconSpec emptyRosterSlot = new IconSpec("minecraft:tinted_glass", 9000, false);
    public IconSpec vsIcon = new IconSpec("minecraft:netherite_sword", 9000, true);
    public IconSpec confirmLead = new IconSpec("minecraft:emerald_block", 9000, true);
    public IconSpec statusClock = new IconSpec("minecraft:clock", 9000, false);
    public IconSpec rulesBook = new IconSpec("minecraft:book", 9000, false);
    public IconSpec prizePool = new IconSpec("minecraft:gold_block", 9000, true);
    public IconSpec playersDrafting = new IconSpec("minecraft:spyglass", 9000, false);
    public IconSpec roundBadge = new IconSpec("minecraft:name_tag", 9000, false);
    public IconSpec adminPanel = new IconSpec("minecraft:command_block", 9000, false);

    public static class MenuTitleConfig {
        public String vanillaTitle;
        public String resourcePackTitle;

        public MenuTitleConfig() {
        }

        public MenuTitleConfig(String vanillaTitle, String resourcePackTitle) {
            this.vanillaTitle = vanillaTitle;
            this.resourcePackTitle = resourcePackTitle;
        }

        public Component resolve(boolean usePack) {
            if (usePack && resourcePackTitle != null && !resourcePackTitle.isEmpty()) {
                return Component.literal(resourcePackTitle)
                        .withStyle(Style.EMPTY.withFont(GUI_FONT).withColor(0xFFFFFF));
            }
            return Component.literal(vanillaTitle != null ? vanillaTitle : "");
        }
    }

    public static class IconSpec {
        public String vanillaItemId;
        public int packModelData;
        public boolean glint;

        public IconSpec() {
        }

        public IconSpec(String vanillaItemId, int packModelData, boolean glint) {
            this.vanillaItemId = vanillaItemId;
            this.packModelData = packModelData;
            this.glint = glint;
        }
    }

    private static Map<String, IconSpec> createDefaultTierIcons() {
        Map<String, IconSpec> map = new LinkedHashMap<>();
        map.put(DraftTier.IRON.getKey(), new IconSpec("minecraft:iron_nugget", 9001, false));
        map.put(DraftTier.EMERALD.getKey(), new IconSpec("minecraft:emerald", 9002, false));
        map.put(DraftTier.SAPPHIRE.getKey(), new IconSpec("minecraft:diamond", 9003, false));
        map.put(DraftTier.AMETHYST.getKey(), new IconSpec("minecraft:amethyst_shard", 9004, false));
        map.put(DraftTier.APEX.getKey(), new IconSpec("minecraft:nether_star", 9005, true));
        return map;
    }

    private static Map<String, String> createDefaultTierGlassPanes() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put(DraftTier.IRON.getKey(), "minecraft:gray_stained_glass_pane");
        map.put(DraftTier.EMERALD.getKey(), "minecraft:lime_stained_glass_pane");
        map.put(DraftTier.SAPPHIRE.getKey(), "minecraft:light_blue_stained_glass_pane");
        map.put(DraftTier.AMETHYST.getKey(), "minecraft:purple_stained_glass_pane");
        map.put(DraftTier.APEX.getKey(), "minecraft:yellow_stained_glass_pane");
        return map;
    }

    public static GuiThemeConfig createDefault() {
        return new GuiThemeConfig();
    }

    public static boolean deepMergeMissing(JsonObject target, JsonObject defaults) {
        if (target == null || defaults == null) {
            return false;
        }
        boolean changed = false;
        for (Map.Entry<String, JsonElement> entry : defaults.entrySet()) {
            String key = entry.getKey();
            JsonElement defaultVal = entry.getValue();
            if (!target.has(key) || target.get(key) == null || target.get(key).isJsonNull()) {
                target.add(key, defaultVal.deepCopy());
                changed = true;
            } else if (target.get(key).isJsonObject() && defaultVal.isJsonObject()) {
                if (deepMergeMissing(target.getAsJsonObject(key), defaultVal.getAsJsonObject())) {
                    changed = true;
                }
            }
        }
        return changed;
    }

    public static boolean upgradeLegacyThemeJson(JsonObject root) {
        if (root == null) {
            return false;
        }
        boolean changed = false;
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            JsonElement el = entry.getValue();
            if (el instanceof JsonPrimitive prim && prim.isString()) {
                String val = prim.getAsString();
                String upgraded = upgradeLegacyThemeString(val);
                if (!upgraded.equals(val)) {
                    entry.setValue(new JsonPrimitive(upgraded));
                    changed = true;
                }
            } else if (el instanceof JsonObject childObj) {
                if (upgradeLegacyThemeJson(childObj)) {
                    changed = true;
                }
            } else if (el instanceof JsonArray arr) {
                if (upgradeLegacyThemeArray(arr)) {
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static boolean upgradeLegacyThemeArray(JsonArray arr) {
        boolean changed = false;
        for (int i = 0; i < arr.size(); i++) {
            JsonElement el = arr.get(i);
            if (el instanceof JsonPrimitive prim && prim.isString()) {
                String val = prim.getAsString();
                String upgraded = upgradeLegacyThemeString(val);
                if (!upgraded.equals(val)) {
                    arr.set(i, new JsonPrimitive(upgraded));
                    changed = true;
                }
            } else if (el instanceof JsonObject childObj) {
                if (upgradeLegacyThemeJson(childObj)) {
                    changed = true;
                }
            } else if (el instanceof JsonArray nestedArr) {
                if (upgradeLegacyThemeArray(nestedArr)) {
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static String upgradeLegacyThemeString(String val) {
        String result = val.replace("\uF808", "\uF830");
        if (result.contains("rtourna:")) {
            result = result.replace("rtourna:", "pokedraft:");
        } else if (result.equals("rtourna")) {
            result = "pokedraft";
        }
        return result;
    }

    public IconSpec getTierIcon(DraftTier tier) {
        if (tier == null) {
            return tierIcons.get(DraftTier.IRON.getKey());
        }
        IconSpec spec = tierIcons.get(tier.getKey());
        return spec != null ? spec : createDefaultTierIcons().get(tier.getKey());
    }

    public IconSpec getTierGlassPaneSpec(DraftTier tier) {
        String key = tier != null ? tier.getKey() : DraftTier.IRON.getKey();
        String itemId = tierGlassPanes != null ? tierGlassPanes.get(key) : null;
        if (itemId == null || itemId.isEmpty()) {
            itemId = createDefaultTierGlassPanes().get(key);
        }
        return new IconSpec(itemId, 9000, false);
    }

    public ItemStack buildFiller() {
        if (useResourcePack) {
            return ItemStack.EMPTY;
        }
        return buildIcon(divider, Component.literal(" "), List.of(), false, false);
    }

    public ItemStack buildVanillaPane(String itemId, Component name, List<Component> lore) {
        IconSpec spec = new IconSpec(itemId, 9000, false);
        return buildIcon(spec, name, lore, false, true);
    }

    public ItemStack buildIcon(
            IconSpec spec,
            Component name,
            List<Component> lore,
            boolean forceGlint,
            boolean useInvisibleWhenPackEnabled
    ) {
        IconSpec fallback = new IconSpec("minecraft:paper", 9000, false);
        IconSpec sourceSpec = spec != null ? spec : fallback;

        ItemStack stack;
        if (useResourcePack) {
            int modelData = useInvisibleWhenPackEnabled
                    ? (invisibleHitbox != null ? invisibleHitbox.packModelData : 9000)
                    : sourceSpec.packModelData;
            if (modelData > 0) {
                stack = new ItemStack(Items.PAPER);
                stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(modelData));
            } else {
                stack = new ItemStack(resolveItem(sourceSpec.vanillaItemId));
            }
        } else {
            stack = new ItemStack(resolveItem(sourceSpec.vanillaItemId));
        }

        if (name != null) {
            stack.set(DataComponents.CUSTOM_NAME, nonItalic(name));
        }

        if (lore != null && !lore.isEmpty()) {
            List<Component> cleanLore = new ArrayList<>(lore.size());
            for (Component line : lore) {
                cleanLore.add(nonItalic(line));
            }
            stack.set(DataComponents.LORE, new ItemLore(cleanLore));
        }

        if (forceGlint || sourceSpec.glint) {
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }

        stack.set(DataComponents.HIDE_ADDITIONAL_TOOLTIP, Unit.INSTANCE);
        return stack;
    }

    public ItemStack applyTooltip(ItemStack stack, Component name, List<Component> lore, boolean forceGlint) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (name != null) {
            stack.set(DataComponents.CUSTOM_NAME, nonItalic(name));
        }
        if (lore != null && !lore.isEmpty()) {
            List<Component> cleanLore = new ArrayList<>(lore.size());
            for (Component line : lore) {
                cleanLore.add(nonItalic(line));
            }
            stack.set(DataComponents.LORE, new ItemLore(cleanLore));
        }
        if (forceGlint) {
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        stack.set(DataComponents.HIDE_ADDITIONAL_TOOLTIP, Unit.INSTANCE);
        return stack;
    }

    public static Component nonItalic(String text) {
        return Component.empty().setStyle(Style.EMPTY.withItalic(false)).append(Component.literal(text));
    }

    public static Component nonItalic(Component component) {
        return Component.empty().setStyle(Style.EMPTY.withItalic(false)).append(component);
    }

    public static String tierLegacyColor(DraftTier tier) {
        if (tier == null) return "§7";
        return switch (tier) {
            case IRON -> "§7";
            case EMERALD -> "§a";
            case SAPPHIRE -> "§b";
            case AMETHYST -> "§d";
            case APEX -> "§6";
        };
    }

    public static String tierDisplayName(DraftTier tier) {
        if (tier == null) return "Iron";
        return switch (tier) {
            case IRON -> "Iron";
            case EMERALD -> "Emerald";
            case SAPPHIRE -> "Sapphire";
            case AMETHYST -> "Amethyst";
            case APEX -> "Apex";
        };
    }

    private static Item resolveItem(String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return Items.PAPER;
        }
        ResourceLocation location = ResourceLocation.tryParse(itemId);
        if (location == null) {
            return Items.PAPER;
        }
        Item item = BuiltInRegistries.ITEM.get(location);
        return item != Items.AIR ? item : Items.PAPER;
    }
}
