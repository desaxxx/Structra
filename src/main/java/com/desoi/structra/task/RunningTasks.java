package com.desoi.structra.task;

import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Running writes, pastes and undos by id. Used from the main thread only.
 */
public final class RunningTasks {

    private static final Map<Integer, RunningTask> TASKS = new LinkedHashMap<>();
    private static int nextId = 1;

    private RunningTasks() {
    }

    public static @NotNull RunningTask start(@NotNull RunningTask.Kind kind, @NotNull String target, @NotNull CommandSender owner) {
        RunningTask task = new RunningTask(nextId++, kind, target, owner);
        TASKS.put(task.getId(), task);
        return task;
    }

    public static void finish(@NotNull RunningTask task) {
        TASKS.remove(task.getId(), task);
        task.setTerminator(null);
    }

    public static @Nullable RunningTask get(int id) {
        return TASKS.get(id);
    }

    /** Oldest first. */
    public static @NotNull List<RunningTask> all() {
        return new ArrayList<>(TASKS.values());
    }

    /**
     * Stops the task where it is.
     * @return false if it is in a stage that cannot be stopped (saving its file)
     */
    public static boolean terminate(@NotNull RunningTask task) {
        Runnable terminator = task.takeTerminator();
        if (terminator == null) return false;
        TASKS.remove(task.getId(), task);
        terminator.run();
        return true;
    }

    /** Tasks do not survive a restart or reload. */
    public static void clear() {
        TASKS.clear();
        nextId = 1;
    }
}
