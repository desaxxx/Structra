package com.desoi.structra.loader;

import com.desoi.structra.Structra;
import com.desoi.structra.history.HistoryLocks;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.entityhandler.EntityCategory;
import com.desoi.structra.service.entityhandler.EntityOptions;
import com.desoi.structra.util.JsonHelper;
import com.desoi.structra.writer.StructureWriteTask;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * The history saved before a paste or clear, from the moment the paste starts until its last history file update.
 * The history stays locked meanwhile. The update adds the UUIDs the paste spawned ("SpawnedEntities") and brings the
 * history's entities up to date with the world as the paste started: the history writer collected the area's entities
 * when it started, and the paste starts only when it is done.
 */
@NotNullByDefault
final class HistoryChanges {

    private final String historyName;
    private final List<UUID> spawned = new ArrayList<>();
    // entities the history writer saved that are gone by the time the paste starts, and entities that entered the
    // area while the history was being written
    private final Set<String> gone = new HashSet<>();
    private final Map<String, List<ObjectNode>> late = new LinkedHashMap<>();

    private HistoryChanges(String historyName) {
        this.historyName = historyName;
    }

    /**
     * Locks the loader's history and collects what changed in the area while it was written.
     *
     * @return null if the loader saved no history
     */
    static @Nullable HistoryChanges start(StructureLoader loader) {
        String name = loader.getHistoryName();
        if (name == null) return null;
        HistoryLocks.lock(name);
        HistoryChanges changes = new HistoryChanges(name);
        changes.collect(loader);
        return changes;
    }

    void addSpawned(UUID entityId) {
        spawned.add(entityId);
    }

    private void collect(StructureLoader loader) {
        Set<UUID> saved = loader.getHistoryEntityIds();
        if (saved == null) return;
        for (UUID id : saved) {
            if (Bukkit.getEntity(id) == null) gone.add(id.toString());
        }

        World world = loader.getOriginWorld();
        Position min = loader.getMinPosition();
        Position max = loader.getMaxPosition();
        BoundingBox area = BoundingBox.of(min.toLocation(world), max.copy().add(new Position(1, 1, 1)).toLocation(world));
        Collection<Entity> entered = world.getNearbyEntities(area, e -> !saved.contains(e.getUniqueId())
                && EntityOptions.ALL.allows(EntityCategory.of(e.getType().name())));
        for (Entity entity : entered) {
            Position blockPosition = Position.fromLocation(entity.getLocation(), false);
            Position relative = blockPosition.copy().subtract(min);
            if (relative.getX() < 0 || relative.getY() < 0 || relative.getZ() < 0) continue;
            if (blockPosition.getX() > max.getX() || blockPosition.getY() > max.getY() || blockPosition.getZ() > max.getZ()) continue;

            ObjectNode node = StructureWriteTask.entityNode(entity, blockPosition.toLocation(world), true);
            if (node != null) late.computeIfAbsent(relative.separatedByComma(), k -> new ArrayList<>()).add(node);
        }
    }

    /** Writes the changes to the history file off the main thread, then releases its lock. */
    void write() {
        File file = new File(Structra.getInstance().getHistoryFolder(), historyName + Structra.FILE_EXTENSION);
        List<UUID> spawnedCopy = new ArrayList<>(spawned);
        Set<String> goneCopy = new HashSet<>(gone);
        Map<String, List<ObjectNode>> lateCopy = new LinkedHashMap<>(late);
        rewrite(file, historyName, root -> apply(root, spawnedCopy, goneCopy, lateCopy));
    }

    /**
     * Reads, changes and atomically writes a history file off the main thread, then releases its lock. Releases the
     * lock at once if the file no longer exists.
     */
    static void rewrite(File file, String lock, Consumer<ObjectNode> change) {
        if (!file.exists()) {
            HistoryLocks.unlock(lock);
            return;
        }

        Structra plugin = Structra.getInstance();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (!(JsonHelper.OBJECT_MAPPER.readTree(file) instanceof ObjectNode root)) return;
                change.accept(root);
                JsonHelper.writeAtomically(file, root);
            } catch (IOException e) {
                if (plugin.isEnabled()) plugin.getLogger().log(Level.WARNING, "Failed to update history file '%s'".formatted(file.getName()), e);
            } finally {
                HistoryLocks.unlock(lock);
            }
        });
    }

    private static void apply(ObjectNode root, List<UUID> spawned, Set<String> gone, Map<String, List<ObjectNode>> late) {
        ArrayNode spawnedNode = root.withArray("SpawnedEntities");
        for (UUID uuid : spawned) spawnedNode.add(uuid.toString());

        ObjectNode entitiesNode = JsonHelper.getOrCreate(root, "Entities");
        if (!gone.isEmpty()) {
            Iterator<Map.Entry<String, JsonNode>> lists = entitiesNode.properties().iterator();
            while (lists.hasNext()) {
                if (!(lists.next().getValue() instanceof ArrayNode list)) continue;
                for (int i = list.size() - 1; i >= 0; i--) {
                    if (gone.contains(list.get(i).path("UUID").asText())) list.remove(i);
                }
                if (list.isEmpty()) lists.remove();
            }
        }
        for (Map.Entry<String, List<ObjectNode>> entry : late.entrySet()) {
            ArrayNode list = JsonHelper.getOrCreateArray(entitiesNode, entry.getKey());
            entry.getValue().forEach(list::add);
        }
    }
}
