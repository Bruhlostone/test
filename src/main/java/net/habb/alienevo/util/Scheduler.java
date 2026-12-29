package net.habb.alienevo.util;

import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/** The KubeJS {@code server.scheduleInTicks} calls. */
public final class Scheduler {
    private static final List<Task> TASKS = new ArrayList<>();

    private Scheduler() {
    }

    public static void later(int ticks, Runnable action) {
        TASKS.add(new Task(ticks, action));
    }

    /** KubeJS {@code server.schedule(number)} counted milliseconds; it ran on the first tick after that long. */
    public static void laterMillis(double millis, Runnable action) {
        later(Math.max(1, (int) Math.ceil(millis / 50.0)), action);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        List<Task> due = new ArrayList<>();
        TASKS.removeIf(task -> {
            if (--task.remaining <= 0) {
                due.add(task);
                return true;
            }
            return false;
        });
        due.forEach(task -> task.action.run());
    }

    public static void clear() {
        TASKS.clear();
    }

    private static final class Task {
        private int remaining;
        private final Runnable action;

        private Task(int remaining, Runnable action) {
            this.remaining = remaining;
            this.action = action;
        }
    }
}
