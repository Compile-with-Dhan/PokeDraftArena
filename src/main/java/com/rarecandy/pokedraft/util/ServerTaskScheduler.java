package com.rarecandy.pokedraft.util;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;

public class ServerTaskScheduler {

    private static final List<ScheduledTask> ACTIVE_TASKS = new ArrayList<>();
    private static final List<ScheduledTask> PENDING_ADD = new ArrayList<>();
    private static boolean ticking = false;

    public static ScheduledTask scheduleDelayed(int delayTicks, Runnable action) {
        return scheduleTask(Math.max(0, delayTicks), 0, task -> action.run());
    }

    public static ScheduledTask scheduleRepeating(int initialDelayTicks, int intervalTicks, Consumer<ScheduledTask> action) {
        return scheduleTask(Math.max(0, initialDelayTicks), Math.max(1, intervalTicks), action);
    }

    private static ScheduledTask scheduleTask(int initialDelayTicks, int intervalTicks, Consumer<ScheduledTask> action) {
        ScheduledTask task = new ScheduledTask(initialDelayTicks, intervalTicks, action);
        if (ticking) {
            PENDING_ADD.add(task);
        } else {
            ACTIVE_TASKS.add(task);
        }
        return task;
    }

    public static void clearAll() {
        for (ScheduledTask task : ACTIVE_TASKS) {
            task.cancel();
        }
        for (ScheduledTask task : PENDING_ADD) {
            task.cancel();
        }
        ACTIVE_TASKS.clear();
        PENDING_ADD.clear();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (ACTIVE_TASKS.isEmpty() && PENDING_ADD.isEmpty()) {
            return;
        }

        if (!PENDING_ADD.isEmpty()) {
            ACTIVE_TASKS.addAll(PENDING_ADD);
            PENDING_ADD.clear();
        }

        ticking = true;
        Iterator<ScheduledTask> iterator = ACTIVE_TASKS.iterator();
        while (iterator.hasNext()) {
            ScheduledTask task = iterator.next();
            if (task.isCancelled()) {
                iterator.remove();
                continue;
            }

            if (task.remainingTicks > 0) {
                task.remainingTicks--;
                continue;
            }

            task.action.accept(task);

            if (task.isCancelled() || task.intervalTicks <= 0) {
                iterator.remove();
            } else {
                task.remainingTicks = task.intervalTicks - 1;
            }
        }
        ticking = false;

        if (!PENDING_ADD.isEmpty()) {
            ACTIVE_TASKS.addAll(PENDING_ADD);
            PENDING_ADD.clear();
        }
    }

    public static final class ScheduledTask {
        private int remainingTicks;
        private final int intervalTicks;
        private final Consumer<ScheduledTask> action;
        private boolean cancelled;

        private ScheduledTask(int remainingTicks, int intervalTicks, Consumer<ScheduledTask> action) {
            this.remainingTicks = remainingTicks;
            this.intervalTicks = intervalTicks;
            this.action = action;
            this.cancelled = false;
        }

        public void cancel() {
            this.cancelled = true;
        }

        public boolean isCancelled() {
            return cancelled;
        }
    }
}
