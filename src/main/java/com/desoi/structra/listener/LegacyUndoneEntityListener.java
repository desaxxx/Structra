package com.desoi.structra.listener;

import com.desoi.structra.history.UndoneHistories;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * 1.17 replacement of {@link UndoneEntityListener}: removes pasted entities of an undone history when they are added
 * to the world, which includes loading from a chunk. It fires for every added entity (spawns too), so newer servers use
 * the batched entities load event instead. The entity is still being added when this fires, so it is removed one tick later.
 */
public class LegacyUndoneEntityListener implements Listener {

    private final @NotNull Plugin plugin;
    private final @NotNull UndoneHistories undoneHistories;

    public LegacyUndoneEntityListener(@NotNull Plugin plugin, @NotNull UndoneHistories undoneHistories) {
        this.plugin = plugin;
        this.undoneHistories = undoneHistories;
    }

    @EventHandler
    public void onEntityAddToWorld(EntityAddToWorldEvent event) {
        Entity entity = event.getEntity();
        if (!undoneHistories.isFromUndoneHistory(entity)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (entity.isValid()) entity.remove();
        });
    }
}
