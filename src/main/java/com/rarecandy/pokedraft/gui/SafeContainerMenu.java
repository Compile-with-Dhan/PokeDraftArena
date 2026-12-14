package com.rarecandy.pokedraft.gui;

import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class SafeContainerMenu extends ChestMenu {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ThreadLocal<Boolean> IN_CLICK_DISPATCH = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @FunctionalInterface
    public interface ClickHandler {
        void onClick(int slotId, int button, ClickType clickType);
    }

    private static final Set<UUID> INTERNAL_TRANSITIONS = ConcurrentHashMap.newKeySet();

    private final int containerSize;
    private final ClickHandler clickHandler;
    private final Consumer<Boolean> closeHandler;
    private boolean closeHandled = false;

    private SafeContainerMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInventory,
            Container container,
            int rows,
            ClickHandler clickHandler,
            Consumer<Boolean> closeHandler
    ) {
        super(menuType, containerId, playerInventory, container, rows);
        this.containerSize = rows * 9;
        this.clickHandler = clickHandler;
        this.closeHandler = closeHandler;
    }

    public static void markInternalTransition(UUID uuid) {
        if (uuid != null) {
            INTERNAL_TRANSITIONS.add(uuid);
        }
    }

    public static boolean consumeInternalTransition(UUID uuid) {
        return uuid != null && INTERNAL_TRANSITIONS.remove(uuid);
    }

    public static void open(
            ServerPlayer player,
            SimpleContainer container,
            Component title,
            BiConsumer<Integer, ClickType> clickHandler,
            Runnable onCloseHandler
    ) {
        open(player, container, title, clickHandler, manual -> {
            if (onCloseHandler != null) {
                onCloseHandler.run();
            }
        });
    }

    public static void open(
            ServerPlayer player,
            SimpleContainer container,
            Component title,
            BiConsumer<Integer, ClickType> clickHandler,
            Consumer<Boolean> closeHandler
    ) {
        ClickHandler wrapped = clickHandler == null
                ? null
                : (slotId, button, clickType) -> clickHandler.accept(slotId, clickType);
        open(player, container, title, wrapped, closeHandler);
    }

    public static void open(
            ServerPlayer player,
            SimpleContainer container,
            Component title,
            ClickHandler clickHandler,
            Consumer<Boolean> closeHandler
    ) {
        if (player == null || container == null) {
            return;
        }
        int size = container.getContainerSize();
        int rows;
        MenuType<?> menuType;
        if (size == 27) {
            rows = 3;
            menuType = MenuType.GENERIC_9x3;
        } else if (size == 45) {
            rows = 5;
            menuType = MenuType.GENERIC_9x5;
        } else {
            rows = 6;
            menuType = MenuType.GENERIC_9x6;
        }

        Runnable openTask = () -> {
            try {
                player.openMenu(new SimpleMenuProvider(
                        (id, inv, p) -> new SafeContainerMenu(menuType, id, inv, container, rows, clickHandler, closeHandler),
                        title
                ));
            } catch (Throwable t) {
                LOGGER.error("[PokeDraft] Failed to open menu for {}", player.getScoreboardName(), t);
                player.sendSystemMessage(Component.literal("§c[PokeDraft] Failed to open menu: " + describeError(t)));
            }
        };

        if (Boolean.TRUE.equals(IN_CLICK_DISPATCH.get()) && player.server != null) {
            markInternalTransition(player.getUUID());
            player.server.execute(openTask);
        } else {
            openTask.run();
        }
    }

    public static void closeSafely(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Runnable closeTask = () -> {
            try {
                player.closeContainer();
            } catch (Throwable t) {
                LOGGER.error("[PokeDraft] Failed to close menu for {}", player.getScoreboardName(), t);
            }
        };
        if (player.server != null) {
            player.server.execute(closeTask);
        } else {
            closeTask.run();
        }
    }

    public static String describeError(Throwable t) {
        if (t == null) {
            return "unknown error";
        }
        String msg = t.getMessage();
        if (msg == null || msg.isBlank()) {
            return t.getClass().getSimpleName();
        }
        return msg.length() > 120 ? msg.substring(0, 120) : msg;
    }

    public static void refresh(ServerPlayer player) {
        if (player != null && player.containerMenu instanceof SafeContainerMenu menu) {
            menu.broadcastChanges();
        }
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        setCarried(ItemStack.EMPTY);
        if (player instanceof ServerPlayer serverPlayer) {
            broadcastChanges();
            serverPlayer.inventoryMenu.broadcastChanges();
        }
        if (slotId >= 0 && slotId < containerSize && clickHandler != null) {
            if (clickType == ClickType.PICKUP || clickType == ClickType.QUICK_MOVE || clickType == ClickType.CLONE) {
                IN_CLICK_DISPATCH.set(Boolean.TRUE);
                try {
                    clickHandler.onClick(slotId, button, clickType);
                } catch (Throwable e) {
                    LOGGER.error("[PokeDraft] Studio menu click failed at slot " + slotId, e);
                    if (player instanceof ServerPlayer serverPlayer) {
                        serverPlayer.sendSystemMessage(Component.literal("§c[PokeDraft] Menu click failed at slot "
                                + slotId + ": " + describeError(e)));
                    }
                } finally {
                    IN_CLICK_DISPATCH.set(Boolean.FALSE);
                }
            }
        }
        setCarried(ItemStack.EMPTY);
        if (player instanceof ServerPlayer serverPlayer) {
            broadcastChanges();
            serverPlayer.inventoryMenu.broadcastChanges();
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return false;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return false;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!closeHandled && closeHandler != null) {
            closeHandled = true;
            boolean manual = !consumeInternalTransition(player.getUUID());
            closeHandler.accept(manual);
        }
    }
}
