package com.desoi.structra.listener;

import com.desoi.structra.history.UndoneHistories;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Removes pasted entities of an undone history when their chunk loads (they were unloaded during the undo).
 * {@link EntitiesLoadEvent} is missing on 1.17: check {@link com.desoi.structra.util.Util#classExists(String)} before
 * loading this class at all (registering it reflects over its methods and would fail there), and use
 * {@link LegacyUndoneEntityListener} there instead.
 */
public class UndoneEntityListener implements Listener {

    private final @NotNull UndoneHistories undoneHistories;

    public UndoneEntityListener(@NotNull UndoneHistories undoneHistories) {
        this.undoneHistories = undoneHistories;
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        if (undoneHistories.isEmpty()) return;
        for (Entity entity : event.getEntities()) {
            if (undoneHistories.isFromUndoneHistory(entity)) entity.remove();
        }
    }
}
