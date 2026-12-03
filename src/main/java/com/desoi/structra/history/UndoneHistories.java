package com.desoi.structra.history;

import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Names of the histories that were undone, kept across restarts. Entities tagged with one of them that were in
 * unloaded chunks during the undo are removed when their chunk loads.
 */
public final class UndoneHistories {

    private final @NotNull Plugin plugin;
    private final @NotNull File file;
    private final Set<String> names = ConcurrentHashMap.newKeySet();
    private final Object writeLock = new Object();

    public UndoneHistories(@NotNull Plugin plugin, @NotNull File file) {
        this.plugin = plugin;
        this.file = file;
        load();
    }

    private void load() {
        if (!file.exists()) return;
        try {
            JsonNode root = JsonHelper.OBJECT_MAPPER.readTree(file);
            if (root instanceof ArrayNode array) {
                for (JsonNode name : array) {
                    if (name.isTextual()) names.add(name.asText());
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Failed to read '%s'".formatted(file.getName()), e);
        }
    }

    public boolean contains(@Nullable String historyName) {
        return historyName != null && names.contains(historyName);
    }

    public boolean isEmpty() {
        return names.isEmpty();
    }

    /** Whether the entity was pasted by a history that was undone since. */
    public boolean isFromUndoneHistory(@NotNull Entity entity) {
        if (names.isEmpty()) return false;
        return contains(entity.getPersistentDataContainer().get(HistoryFile.HISTORY_TAG, PersistentDataType.STRING));
    }

    /** Records an undone history and saves the list asynchronously. */
    public void add(@NotNull String historyName) {
        if (!names.add(historyName)) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, this::save);
    }

    /** Writes the current list. Safe to call from any thread; the last write always holds the latest names. */
    public void save() {
        synchronized (writeLock) {
            ArrayNode array = JsonHelper.OBJECT_MAPPER.createArrayNode();
            new TreeSet<>(names).forEach(array::add);
            try {
                JsonHelper.writeAtomically(file, array);
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Failed to save '%s'".formatted(file.getName()), e);
            }
        }
    }
}
