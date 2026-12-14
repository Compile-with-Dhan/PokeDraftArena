package com.rarecandy.pokedraft.compat;

import com.rarecandy.pokedraft.config.ConfigManager;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class EconomyBridge {

    private enum Backend {
        VAULT,
        ESSENTIALS,
        PIXELMON
    }

    private static volatile Backend activeBackend = Backend.PIXELMON;
    private static volatile String activeLabel = "Pixelmon BankAccount";

    private static Object vaultProvider;
    private static Method vaultGetBalance;
    private static Method vaultHas;
    private static Method vaultWithdraw;
    private static Method vaultDeposit;
    private static Method vaultResponseSuccess;
    private static Method bukkitGetOfflinePlayer;

    private static Object essentialsPlugin;
    private static Method essGetUser;
    private static Method essUserGetMoney;
    private static Method essUserCanAfford;
    private static Method essUserTakeMoney;
    private static Method essUserGiveMoney;

    private static Method essGetMoneyExact;
    private static Method essHasEnough;
    private static Method essSubtract;
    private static Method essAdd;

    private EconomyBridge() {
    }

    public static synchronized void init() {
        resetHandles();
        String configured = ConfigManager.economyProvider != null
                ? ConfigManager.economyProvider.trim().toLowerCase(Locale.ROOT)
                : "auto";

        switch (configured) {
            case "vault" -> {
                if (!tryHookVault()) {
                    System.out.println("[PokeDraft] Configured economyProvider 'vault' is unavailable. Falling back to Pixelmon BankAccount.");
                    activatePixelmon();
                }
            }
            case "essentials", "essentialsx" -> {
                if (!tryHookEssentials()) {
                    System.out.println("[PokeDraft] Configured economyProvider 'essentials' is unavailable. Falling back to Pixelmon BankAccount.");
                    activatePixelmon();
                }
            }
            case "pixelmon" -> activatePixelmon();
            default -> {
                if (!tryHookVault() && !tryHookEssentials()) {
                    activatePixelmon();
                }
            }
        }

        System.out.println("[PokeDraft] Economy provider active: " + activeLabel);
    }

    private static void resetHandles() {
        vaultProvider = null;
        vaultGetBalance = null;
        vaultHas = null;
        vaultWithdraw = null;
        vaultDeposit = null;
        vaultResponseSuccess = null;
        bukkitGetOfflinePlayer = null;
        essentialsPlugin = null;
        essGetUser = null;
        essUserGetMoney = null;
        essUserCanAfford = null;
        essUserTakeMoney = null;
        essUserGiveMoney = null;
        essGetMoneyExact = null;
        essHasEnough = null;
        essSubtract = null;
        essAdd = null;
    }

    private static void activatePixelmon() {
        activeBackend = Backend.PIXELMON;
        activeLabel = "Pixelmon BankAccount";
    }

    private static Class<?> loadClass(ClassLoader preferred, String name) throws ClassNotFoundException {
        if (preferred != null) {
            try {
                return Class.forName(name, true, preferred);
            } catch (ClassNotFoundException ignored) {
            }
        }
        return Class.forName(name);
    }

    private static Object getPluginInstance(String pluginName) {
        try {
            Class<?> bukkitCls = Class.forName("org.bukkit.Bukkit");
            Object pm = bukkitCls.getMethod("getPluginManager").invoke(null);
            if (pm == null) {
                return null;
            }
            Boolean enabled = (Boolean) pm.getClass().getMethod("isPluginEnabled", String.class).invoke(pm, pluginName);
            if (!Boolean.TRUE.equals(enabled)) {
                return null;
            }
            return pm.getClass().getMethod("getPlugin", String.class).invoke(pm, pluginName);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean tryHookVault() {
        try {
            Class<?> bukkitCls = Class.forName("org.bukkit.Bukkit");
            Object server = bukkitCls.getMethod("getServer").invoke(null);
            if (server == null) {
                return false;
            }
            Object vaultPlugin = getPluginInstance("Vault");
            ClassLoader vaultCl = vaultPlugin != null ? vaultPlugin.getClass().getClassLoader() : bukkitCls.getClassLoader();
            Class<?> econCls = loadClass(vaultCl, "net.milkbowl.vault.economy.Economy");
            Object servicesMgr = server.getClass().getMethod("getServicesManager").invoke(server);
            Object rsp = servicesMgr.getClass().getMethod("getRegistration", Class.class).invoke(servicesMgr, econCls);
            if (rsp == null) {
                return false;
            }
            Object provider = rsp.getClass().getMethod("getProvider").invoke(rsp);
            if (provider == null) {
                return false;
            }

            ClassLoader providerCl = provider.getClass().getClassLoader();
            Class<?> offlinePlayerCls = loadClass(bukkitCls.getClassLoader(), "org.bukkit.OfflinePlayer");
            Method offlineLookup = bukkitCls.getMethod("getOfflinePlayer", UUID.class);
            Method getBal = econCls.getMethod("getBalance", offlinePlayerCls);
            Method has = econCls.getMethod("has", offlinePlayerCls, double.class);
            Method withdraw = econCls.getMethod("withdrawPlayer", offlinePlayerCls, double.class);
            Method deposit = econCls.getMethod("depositPlayer", offlinePlayerCls, double.class);
            Class<?> respCls = loadClass(providerCl != null ? providerCl : vaultCl, "net.milkbowl.vault.economy.EconomyResponse");
            Method respOk = respCls.getMethod("transactionSuccess");

            String providerName = provider.getClass().getSimpleName();
            try {
                Object rawName = econCls.getMethod("getName").invoke(provider);
                if (rawName != null && !rawName.toString().isBlank()) {
                    providerName = rawName.toString();
                }
            } catch (Throwable ignored) {
            }

            vaultProvider = provider;
            bukkitGetOfflinePlayer = offlineLookup;
            vaultGetBalance = getBal;
            vaultHas = has;
            vaultWithdraw = withdraw;
            vaultDeposit = deposit;
            vaultResponseSuccess = respOk;
            activeBackend = Backend.VAULT;
            activeLabel = "Vault (" + providerName + ")";
            return true;
        } catch (Throwable ignored) {
            resetHandles();
            return false;
        }
    }

    private static boolean tryHookEssentials() {
        try {
            Object plugin = getPluginInstance("Essentials");
            if (plugin == null) {
                return false;
            }
            ClassLoader essCl = plugin.getClass().getClassLoader();

            Method getUser = null;
            Method userGetMoney = null;
            Method userCanAfford = null;
            Method userTakeMoney = null;
            Method userGiveMoney = null;
            try {
                getUser = plugin.getClass().getMethod("getUser", UUID.class);
                Class<?> userCls = loadClass(essCl, "com.earth2me.essentials.User");
                userGetMoney = userCls.getMethod("getMoney");
                userCanAfford = userCls.getMethod("canAfford", BigDecimal.class);
                userTakeMoney = userCls.getMethod("takeMoney", BigDecimal.class);
                userGiveMoney = userCls.getMethod("giveMoney", BigDecimal.class);
            } catch (Throwable t) {
                System.err.println("[PokeDraft] EssentialsX User API hook failed (" + t.getClass().getSimpleName() + ": " + t.getMessage() + ")");
                getUser = null;
            }

            Method getMoneyExact = null;
            Method hasEnough = null;
            Method subtract = null;
            Method add = null;
            try {
                Class<?> essEconCls = loadClass(essCl, "com.earth2me.essentials.api.Economy");
                getMoneyExact = essEconCls.getMethod("getMoneyExact", UUID.class);
                hasEnough = essEconCls.getMethod("hasEnough", UUID.class, BigDecimal.class);
                subtract = essEconCls.getMethod("subtract", UUID.class, BigDecimal.class);
                add = essEconCls.getMethod("add", UUID.class, BigDecimal.class);
            } catch (Throwable t) {
                if (getUser == null) {
                    System.err.println("[PokeDraft] EssentialsX static Economy API hook failed (" + t.getClass().getSimpleName() + ": " + t.getMessage() + ")");
                }
            }

            boolean hasUserApi = getUser != null && userGetMoney != null && userCanAfford != null && userTakeMoney != null && userGiveMoney != null;
            boolean hasStaticApi = getMoneyExact != null && hasEnough != null && subtract != null && add != null;
            if (!hasUserApi && !hasStaticApi) {
                resetHandles();
                return false;
            }

            essentialsPlugin = plugin;
            if (hasUserApi) {
                essGetUser = getUser;
                essUserGetMoney = userGetMoney;
                essUserCanAfford = userCanAfford;
                essUserTakeMoney = userTakeMoney;
                essUserGiveMoney = userGiveMoney;
            }
            if (hasStaticApi) {
                essGetMoneyExact = getMoneyExact;
                essHasEnough = hasEnough;
                essSubtract = subtract;
                essAdd = add;
            }
            activeBackend = Backend.ESSENTIALS;
            activeLabel = hasUserApi ? "EssentialsX (User API)" : "EssentialsX (Economy API)";
            return true;
        } catch (Throwable t) {
            System.err.println("[PokeDraft] Failed to hook EssentialsX: " + t.getMessage());
            t.printStackTrace();
            resetHandles();
            return false;
        }
    }

    public static String getActiveProviderLabel() {
        return activeLabel;
    }

    public static List<String> getDiagnosticHeader() {
        List<String> lines = new ArrayList<>();
        lines.add("§6--- PokeDraft Economy Diagnostics ---");
        lines.add("§7Config provider: §f" + ConfigManager.economyProvider);
        lines.add("§7Active provider: §e" + activeLabel);
        try {
            Class<?> bukkitCls = Class.forName("org.bukkit.Bukkit");
            Object pm = bukkitCls.getMethod("getPluginManager").invoke(null);
            lines.add("§7Bukkit Bridge: §aDetected");
            lines.add("§7Vault Plugin: " + describeBukkitPlugin(pm, "Vault"));
            lines.add("§7Essentials Plugin: " + describeBukkitPlugin(pm, "Essentials"));
        } catch (Throwable ignored) {
            lines.add("§7Bukkit Bridge: §7Not present (pure NeoForge)");
        }
        if (activeBackend == Backend.ESSENTIALS) {
            lines.add("§7Essentials Hooks: §fUserAPI=" + (essGetUser != null) + ", StaticAPI=" + (essGetMoneyExact != null));
        }
        return lines;
    }

    private static String describeBukkitPlugin(Object pm, String name) {
        if (pm == null) {
            return "§cUnavailable";
        }
        try {
            Object plugin = pm.getClass().getMethod("getPlugin", String.class).invoke(pm, name);
            if (plugin == null) {
                return "§cNot found";
            }
            Boolean enabled = (Boolean) pm.getClass().getMethod("isPluginEnabled", String.class).invoke(pm, name);
            String version = "";
            try {
                Object desc = plugin.getClass().getMethod("getDescription").invoke(plugin);
                Object rawVer = desc.getClass().getMethod("getVersion").invoke(desc);
                if (rawVer != null) {
                    version = " v" + rawVer;
                }
            } catch (Throwable ignored) {
            }
            return Boolean.TRUE.equals(enabled) ? "§aEnabled" + version : "§eLoaded but disabled" + version;
        } catch (Throwable t) {
            return "§cError (" + t.getMessage() + ")";
        }
    }

    private static void logTransactionError(String op, UUID uuid, Throwable t) {
        Throwable cause = t.getCause() != null ? t.getCause() : t;
        System.err.println("[PokeDraft] Economy transaction failure [" + activeLabel + "] op=" + op + " uuid=" + uuid + ": " + cause.getClass().getName() + ": " + cause.getMessage());
        cause.printStackTrace();
    }

    public static CompletableFuture<BigDecimal> getBalance(ServerPlayer player) {
        if (player == null) {
            return CompletableFuture.completedFuture(BigDecimal.ZERO);
        }
        return getBalance(player.getUUID());
    }

    public static CompletableFuture<BigDecimal> getBalance(UUID playerUUID) {
        if (playerUUID == null) {
            return CompletableFuture.completedFuture(BigDecimal.ZERO);
        }
        if (activeBackend == Backend.VAULT) {
            try {
                Object offline = bukkitGetOfflinePlayer.invoke(null, playerUUID);
                double bal = ((Number) vaultGetBalance.invoke(vaultProvider, offline)).doubleValue();
                return CompletableFuture.completedFuture(BigDecimal.valueOf(bal));
            } catch (Throwable t) {
                logTransactionError("getBalance", playerUUID, t);
                return CompletableFuture.completedFuture(null);
            }
        }
        if (activeBackend == Backend.ESSENTIALS) {
            try {
                if (essGetUser != null) {
                    Object user = essGetUser.invoke(essentialsPlugin, playerUUID);
                    if (user != null) {
                        Object money = essUserGetMoney.invoke(user);
                        return CompletableFuture.completedFuture(money instanceof BigDecimal bd ? bd : BigDecimal.ZERO);
                    }
                }
                if (essGetMoneyExact != null) {
                    Object bal = essGetMoneyExact.invoke(null, playerUUID);
                    return CompletableFuture.completedFuture(bal instanceof BigDecimal bd ? bd : BigDecimal.ZERO);
                }
                return CompletableFuture.completedFuture(null);
            } catch (Throwable t) {
                logTransactionError("getBalance", playerUUID, t);
                return CompletableFuture.completedFuture(null);
            }
        }
        return PixelmonCompat.getBalance(playerUUID);
    }

    public static CompletableFuture<Boolean> has(UUID playerUUID, BigDecimal amount) {
        if (playerUUID == null || amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return CompletableFuture.completedFuture(true);
        }
        if (activeBackend == Backend.VAULT) {
            try {
                Object offline = bukkitGetOfflinePlayer.invoke(null, playerUUID);
                boolean ok = Boolean.TRUE.equals(vaultHas.invoke(vaultProvider, offline, amount.doubleValue()));
                return CompletableFuture.completedFuture(ok);
            } catch (Throwable t) {
                logTransactionError("has", playerUUID, t);
                return CompletableFuture.completedFuture(false);
            }
        }
        if (activeBackend == Backend.ESSENTIALS) {
            try {
                if (essGetUser != null) {
                    Object user = essGetUser.invoke(essentialsPlugin, playerUUID);
                    if (user != null) {
                        return CompletableFuture.completedFuture(Boolean.TRUE.equals(essUserCanAfford.invoke(user, amount)));
                    }
                }
                if (essHasEnough != null) {
                    boolean ok = Boolean.TRUE.equals(essHasEnough.invoke(null, playerUUID, amount));
                    return CompletableFuture.completedFuture(ok);
                }
                return CompletableFuture.completedFuture(false);
            } catch (Throwable t) {
                logTransactionError("has", playerUUID, t);
                return CompletableFuture.completedFuture(false);
            }
        }
        return PixelmonCompat.getBalance(playerUUID).thenApply(bal -> bal != null && bal.compareTo(amount) >= 0);
    }

    public static CompletableFuture<Boolean> withdraw(ServerPlayer player, BigDecimal amount) {
        if (player == null) {
            return CompletableFuture.completedFuture(false);
        }
        return withdraw(player.getUUID(), amount);
    }

    public static CompletableFuture<Boolean> withdraw(UUID playerUUID, BigDecimal amount) {
        if (playerUUID == null || amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return CompletableFuture.completedFuture(true);
        }
        if (activeBackend == Backend.VAULT) {
            try {
                Object offline = bukkitGetOfflinePlayer.invoke(null, playerUUID);
                if (!Boolean.TRUE.equals(vaultHas.invoke(vaultProvider, offline, amount.doubleValue()))) {
                    return CompletableFuture.completedFuture(false);
                }
                Object resp = vaultWithdraw.invoke(vaultProvider, offline, amount.doubleValue());
                boolean ok = resp != null && Boolean.TRUE.equals(vaultResponseSuccess.invoke(resp));
                return CompletableFuture.completedFuture(ok);
            } catch (Throwable t) {
                logTransactionError("withdraw", playerUUID, t);
                return CompletableFuture.completedFuture(false);
            }
        }
        if (activeBackend == Backend.ESSENTIALS) {
            try {
                if (essGetUser != null) {
                    Object user = essGetUser.invoke(essentialsPlugin, playerUUID);
                    if (user != null) {
                        if (!Boolean.TRUE.equals(essUserCanAfford.invoke(user, amount))) {
                            return CompletableFuture.completedFuture(false);
                        }
                        essUserTakeMoney.invoke(user, amount);
                        return CompletableFuture.completedFuture(true);
                    }
                }
                if (essHasEnough != null && essSubtract != null) {
                    if (!Boolean.TRUE.equals(essHasEnough.invoke(null, playerUUID, amount))) {
                        return CompletableFuture.completedFuture(false);
                    }
                    essSubtract.invoke(null, playerUUID, amount);
                    return CompletableFuture.completedFuture(true);
                }
                return CompletableFuture.completedFuture(false);
            } catch (Throwable t) {
                logTransactionError("withdraw", playerUUID, t);
                return CompletableFuture.completedFuture(false);
            }
        }
        return PixelmonCompat.withdraw(playerUUID, amount);
    }

    public static CompletableFuture<Boolean> deposit(ServerPlayer player, BigDecimal amount) {
        if (player == null) {
            return CompletableFuture.completedFuture(false);
        }
        return deposit(player.getUUID(), amount);
    }

    public static CompletableFuture<Boolean> deposit(UUID playerUUID, BigDecimal amount) {
        if (playerUUID == null || amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return CompletableFuture.completedFuture(true);
        }
        if (activeBackend == Backend.VAULT) {
            try {
                Object offline = bukkitGetOfflinePlayer.invoke(null, playerUUID);
                Object resp = vaultDeposit.invoke(vaultProvider, offline, amount.doubleValue());
                boolean ok = resp != null && Boolean.TRUE.equals(vaultResponseSuccess.invoke(resp));
                return CompletableFuture.completedFuture(ok);
            } catch (Throwable t) {
                logTransactionError("deposit", playerUUID, t);
                return CompletableFuture.completedFuture(false);
            }
        }
        if (activeBackend == Backend.ESSENTIALS) {
            try {
                if (essGetUser != null) {
                    Object user = essGetUser.invoke(essentialsPlugin, playerUUID);
                    if (user != null) {
                        essUserGiveMoney.invoke(user, amount);
                        return CompletableFuture.completedFuture(true);
                    }
                }
                if (essAdd != null) {
                    essAdd.invoke(null, playerUUID, amount);
                    return CompletableFuture.completedFuture(true);
                }
                return CompletableFuture.completedFuture(false);
            } catch (Throwable t) {
                logTransactionError("deposit", playerUUID, t);
                return CompletableFuture.completedFuture(false);
            }
        }
        return PixelmonCompat.deposit(playerUUID, amount);
    }
}
