package com.desoi.structra.history;

import org.jetbrains.annotations.NotNull;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Histories in use: from the moment a paste starts saving its history until that paste (and its last history file
 * update) finishes, and while a history is being undone. Undoing a locked history is refused, so an undo never runs
 * against a paste that is still going or a history file that is still being updated.
 */
public final class HistoryLocks {

    private static final Set<String> LOCKED = ConcurrentHashMap.newKeySet();

    private HistoryLocks() {
    }

    /** @return false if the history was already locked */
    public static boolean lock(@NotNull String historyName) {
        return LOCKED.add(historyName);
    }

    public static boolean isLocked(@NotNull String historyName) {
        return LOCKED.contains(historyName);
    }

    public static void unlock(@NotNull String historyName) {
        LOCKED.remove(historyName);
    }

    /** Locks do not survive a restart or reload: no task holding one is running anymore. */
    public static void clear() {
        LOCKED.clear();
    }
}
