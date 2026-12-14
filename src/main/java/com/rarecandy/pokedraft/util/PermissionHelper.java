package com.rarecandy.pokedraft.util;

import com.rarecandy.pokedraft.PokeDraftArena;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;

public final class PermissionHelper {

    public static final String PLAY = "pokedraft.play";
    public static final String ADMIN = "pokedraft.admin";
    public static final String JOIN_BRONZE = "pokedraft.join.bronze";
    public static final String JOIN_SILVER = "pokedraft.join.silver";
    public static final String JOIN_MASTERS = "pokedraft.join.masters";

    public static final PermissionNode<Boolean> NODE_PLAY = createNode(
            "play",
            "Play PokeDraft Arena",
            "Allows opening PokeDraft Arena and participating in tournaments.",
            false
    );
    public static final PermissionNode<Boolean> NODE_ADMIN = createNode(
            "admin",
            "Administer PokeDraft Arena",
            "Allows managing arenas, starting tournaments, kicking players, and reloading configs.",
            true
    );
    public static final PermissionNode<Boolean> NODE_JOIN_BRONZE = createNode(
            "join.bronze",
            "Join Bronze Cup",
            "Allows entering Bronze Cup tournaments.",
            false
    );
    public static final PermissionNode<Boolean> NODE_JOIN_SILVER = createNode(
            "join.silver",
            "Join Silver Cup",
            "Allows entering Silver Cup tournaments.",
            false
    );
    public static final PermissionNode<Boolean> NODE_JOIN_MASTERS = createNode(
            "join.masters",
            "Join Grand Masters",
            "Allows entering Grand Masters tournaments.",
            false
    );

    private static final Map<String, PermissionNode<Boolean>> NODES = Map.of(
            PLAY, NODE_PLAY,
            ADMIN, NODE_ADMIN,
            JOIN_BRONZE, NODE_JOIN_BRONZE,
            JOIN_SILVER, NODE_JOIN_SILVER,
            JOIN_MASTERS, NODE_JOIN_MASTERS
    );

    private static volatile boolean bukkitInitialized = false;
    private static Method bukkitGetPlayerMethod;
    private static Method permissibleIsSetMethod;
    private static Method permissibleHasMethod;

    private PermissionHelper() {
    }

    private static PermissionNode<Boolean> createNode(String path, String title, String description, boolean adminOnlyDefault) {
        PermissionNode<Boolean> node = new PermissionNode<>(
                PokeDraftArena.MOD_ID,
                path,
                PermissionTypes.BOOLEAN,
                (player, playerUUID, contexts) -> adminOnlyDefault ? (player != null && player.hasPermissions(2)) : true
        );
        node.setInformation(Component.literal(title), Component.literal(description));
        return node;
    }

    @SubscribeEvent
    public static void onGatherPermissionNodes(PermissionGatherEvent.Nodes event) {
        event.addNodes(NODE_PLAY, NODE_ADMIN, NODE_JOIN_BRONZE, NODE_JOIN_SILVER, NODE_JOIN_MASTERS);
    }

    public static String getTierPermissionNode(String tier) {
        if ("high".equalsIgnoreCase(tier)) {
            return JOIN_MASTERS;
        }
        if ("medium".equalsIgnoreCase(tier)) {
            return JOIN_SILVER;
        }
        return JOIN_BRONZE;
    }

    public static boolean canJoinTier(ServerPlayer player, String tier) {
        return hasPermission(player, PLAY) && hasPermission(player, getTierPermissionNode(tier));
    }

    public static boolean hasAdminPermission(ServerPlayer player) {
        return hasPermission(player, ADMIN);
    }

    public static boolean hasAdminPermission(CommandSourceStack source) {
        return hasPermission(source, ADMIN);
    }

    public static boolean hasPermission(CommandSourceStack source, String nodeName) {
        if (source == null) {
            return false;
        }
        if (source.getEntity() instanceof ServerPlayer player) {
            return hasPermission(player, nodeName);
        }
        if (ADMIN.equals(nodeName)) {
            return source.hasPermission(2);
        }
        return true;
    }

    public static boolean hasPermission(ServerPlayer player, String nodeName) {
        if (player == null || nodeName == null) {
            return false;
        }
        Boolean bukkitResult = resolveBukkitPermission(player.getUUID(), nodeName);
        if (bukkitResult != null) {
            return bukkitResult;
        }
        if (!ADMIN.equals(nodeName)) {
            Boolean bukkitAdmin = resolveBukkitPermission(player.getUUID(), ADMIN);
            if (Boolean.TRUE.equals(bukkitAdmin)) {
                return true;
            }
        }
        PermissionNode<Boolean> node = NODES.get(nodeName);
        if (node != null) {
            try {
                return Boolean.TRUE.equals(PermissionAPI.getPermission(player, node));
            } catch (Throwable ignored) {
            }
        }
        return ADMIN.equals(nodeName) ? player.hasPermissions(2) : true;
    }

    private static Boolean resolveBukkitPermission(UUID uuid, String nodeName) {
        initBukkitReflection();
        if (bukkitGetPlayerMethod == null || permissibleIsSetMethod == null || permissibleHasMethod == null) {
            return null;
        }
        try {
            Object bukkitPlayer = bukkitGetPlayerMethod.invoke(null, uuid);
            if (bukkitPlayer == null) {
                return null;
            }
            Object isSet = permissibleIsSetMethod.invoke(bukkitPlayer, nodeName);
            Object hasPerm = permissibleHasMethod.invoke(bukkitPlayer, nodeName);
            if (Boolean.TRUE.equals(isSet)) {
                return Boolean.TRUE.equals(hasPerm);
            }
            if (Boolean.TRUE.equals(hasPerm)) {
                return Boolean.TRUE;
            }
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void initBukkitReflection() {
        if (bukkitInitialized) {
            return;
        }
        bukkitInitialized = true;
        try {
            Class<?> bukkitClass = Class.forName("org.bukkit.Bukkit");
            Class<?> permissibleClass = Class.forName("org.bukkit.permissions.Permissible");
            bukkitGetPlayerMethod = bukkitClass.getMethod("getPlayer", UUID.class);
            permissibleIsSetMethod = permissibleClass.getMethod("isPermissionSet", String.class);
            permissibleHasMethod = permissibleClass.getMethod("hasPermission", String.class);
        } catch (Throwable ignored) {
            bukkitGetPlayerMethod = null;
            permissibleIsSetMethod = null;
            permissibleHasMethod = null;
        }
    }
}
