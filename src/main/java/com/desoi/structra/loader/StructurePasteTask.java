package com.desoi.structra.loader;

import com.desoi.structra.Structra;
import com.desoi.structra.history.HistoryFile;
import com.desoi.structra.history.HistoryLocks;
import com.desoi.structra.model.IInform;
import com.desoi.structra.model.Position;
import com.desoi.structra.model.Rotation;
import com.desoi.structra.service.entityhandler.EntityCategory;
import com.desoi.structra.service.entityhandler.EntityOptions;
import com.desoi.structra.service.entityhandler.EntityService;
import com.desoi.structra.service.entityhandler.IEntityHandler;
import com.desoi.structra.service.statehandler.IStateHandler;
import com.desoi.structra.service.statehandler.StateService;
import com.desoi.structra.task.RunningTask;
import com.desoi.structra.task.RunningTasks;
import com.desoi.structra.util.JsonHelper;
import com.desoi.structra.util.Util;
import com.desoi.structra.util.Validate;
import com.desoi.structra.writer.StructureWriteTask;
import com.fasterxml.jackson.core.exc.StreamWriteException;
import com.fasterxml.jackson.databind.DatabindException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.NumericNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.*;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * @since 1.0-SNAPSHOT
 */
public class StructurePasteTask implements IInform {

    private static final NamespacedKey HISTORY_TAG = HistoryFile.HISTORY_TAG;
    private static final @Nullable Method IS_ENTITIES_LOADED = findIsEntitiesLoaded();

    private final @NotNull StructureLoader structureLoader;

    private long startNanoTime;
    private final List<UUID> spawnedEntities = new ArrayList<>();
    private final Map<String, UUID> restoredEntities = new HashMap<>();
    // paste with history: entities the history writer saved that are gone by the time the paste starts, and
    // entities that entered the area while the history was being written
    private final Set<String> goneHistoryEntities = new HashSet<>();
    private final Map<String, List<ObjectNode>> lateHistoryEntities = new LinkedHashMap<>();
    private @Nullable String lockedHistory;
    private int entityCount;

    private static final class PendingEntity {
        private final IEntityHandler<Entity> handler;
        private final ObjectNode node;
        private final String ownKey;
        private final Set<String> dependencies;
        private final @Nullable UUID originalId; // history paste only: the entity this node restores
        private int remaining;
        private Location location;

        private PendingEntity(IEntityHandler<Entity> handler, ObjectNode node, String ownKey, Set<String> dependencies, @Nullable UUID originalId) {
            this.handler = handler;
            this.node = node;
            this.ownKey = ownKey;
            this.dependencies = dependencies;
            this.originalId = originalId;
            this.remaining = dependencies.size();
        }
    }

    public StructurePasteTask(@NotNull StructureLoader structureLoader) {
        Validate.notNull(structureLoader, "StructureLoader cannot be null");
        this.structureLoader = structureLoader;

        structureLoader.validateVersion();
    }

    @Override
    public @NotNull CommandSender informer() {
        return structureLoader.informer();
    }

    private boolean silent = false;
    @Override
    public boolean isSilent() {
        return silent;
    }

    @Override
    public void setSilent(boolean silent) {
        this.silent = silent;
    }

    /**
     * Calculate the estimated remaining time.
     * @return Seconds remained
     * @since 1.0.0
     */
    public int estimatedRemainingTime() {
        int size = structureLoader.getPositions().size();
        int batchSize = structureLoader.getBatchSize();
        double periodSeconds = structureLoader.getPeriodTicks() / 20.0;
        return (int) Math.floor((double) (size-1) / batchSize * periodSeconds);
    }

    private boolean running = false;

    /**
     * Execute with a complete task.
     * @param completeTask Task to run after completion.
     * @since 1.0-SNAPSHOT
     */
    public void execute(Runnable completeTask) {
        Validate.notNull(completeTask, "Complete task cannot be null.");
        if(running) {
            Util.tell(structureLoader.getExecutor(), "&cStructure loader is already running!");
            return;
        }
        running = true;
        if (structureLoader.getStructureFile().isHistoryFile()) {
            String name = historyFileName();
            if (!HistoryLocks.lock(name)) {
                Util.tell(structureLoader.getExecutor(), "&cHistory '" + name + "' is still being pasted or undone.");
                running = false;
                return;
            }
            lockedHistory = name;
        } else if (structureLoader.getHistoryName() != null) {
            lockedHistory = structureLoader.getHistoryName();
            HistoryLocks.lock(lockedHistory);
            collectHistoryChanges();
        }
        final boolean undo = structureLoader.getStructureFile().isHistoryFile();
        final RunningTask job = structureLoader.getJob() != null
                ? structureLoader.getJob()
                : RunningTasks.start(undo ? RunningTask.Kind.UNDO : RunningTask.Kind.PASTE, structureLoader.getStructureFile().getFile().getName(), informer());
        job.setStage(job.getKind() == RunningTask.Kind.UNDO ? "undoing" : "pasting");
        job.setProgress(0f);
        startNanoTime = System.nanoTime();
        final int size = structureLoader.getPositions().size();
        final World world = structureLoader.getOriginWorld();
        final ObjectNode tileEntitiesNode = structureLoader.getStructureFile().getTileEntitiesNode();
        final ObjectNode entitiesNode = structureLoader.getStructureFile().getEntitiesNode();
        final boolean hasExtras = !tileEntitiesNode.isEmpty() || !entitiesNode.isEmpty();
        final BlockData[] palette = resolvePalette();

        if (structureLoader.getStructureFile().isHistoryFile()) {
            HistoryFile historyFile = (HistoryFile) structureLoader.getStructureFile();
            ArrayNode spawnedEntities = historyFile.getSpawnedEntities();
            if (spawnedEntities != null) {
                for (JsonNode uuidNode : spawnedEntities) {
                    try {
                        UUID entityId = UUID.fromString(uuidNode.asText());
                        Entity entity = Bukkit.getEntity(entityId);
                        if (entity != null) entity.remove();
                    } catch (IllegalArgumentException ignored) {}
                }
            }

            String historyName = historyFileName();

            Location min = structureLoader.getMinPosition().toLocation(world);
            Location max = structureLoader.getMaxPosition().copy().add(new Position(1,1,1)).toLocation(world);
            BoundingBox box = BoundingBox.of(min, max).expand(1);

            Structra.getInstance().getUndoneHistories().add(historyName);

            final String name = historyName;
            for (Entity e : world.getNearbyEntities(box, e -> name.equals(e.getPersistentDataContainer().get(HISTORY_TAG, PersistentDataType.STRING)))) {
                e.remove();
            }
        }

        entityCount = 0;
        final List<PendingEntity> pendingEntities = collectPendingEntities(entitiesNode);
        final Map<String, List<PendingEntity>> pendingByKey = new HashMap<>();
        for (PendingEntity pending : pendingEntities) {
            for (String key : pending.dependencies) {
                pendingByKey.computeIfAbsent(key, k -> new ArrayList<>()).add(pending);
            }
        }

        BukkitRunnable runnable = new BukkitRunnable() {
            int looped = 0;
            int index = 0;
            float ratio = 0f;

            @Override
            public void run() {
                // information
                ratio = (float) looped / size;
                job.setProgress(ratio);
                inform(String.format("&ePasting Structra to world '%s'... (%.1f%%)", structureLoader.getOriginWorld().getName(), ratio*100));

                //
                for(int i = 0; i < structureLoader.getBatchSize(); i++) {
                    index = i + looped;
                    if(index >= size) {
                        cancel();

                        for (PendingEntity pending : pendingEntities) {
                            if (pending.remaining > 0 && pending.location != null) spawn(pending);
                        }

                        ratio = 1.0f;
                        long elapsedMS = (System.nanoTime() - startNanoTime) / 1_000_000;
                        inform(String.format("&ePasting Structra to world '%s'... (%.1f%%)", structureLoader.getOriginWorld().getName(), ratio*100));
                        inform(String.format("&aPasted '%d blocks and %d entities' to world '%s' in %d ms", size, entityCount, structureLoader.getOriginWorld().getName(), elapsedMS));
                        updateHistoryFile();
                        running = false;
                        RunningTasks.finish(job);
                        completeTask.run();
                        return;
                    }

                    Position blockPosition = structureLoader.getPositions().get(index);
                    Block block = world.getBlockAt(blockPosition.getX(), blockPosition.getY(), blockPosition.getZ());

                    short id = structureLoader.getReorderedBlockDataNode().get(index) instanceof NumericNode idNode ? idNode.shortValue() : -1;
                    boolean blockRead = id != -1;
                    if(!blockRead) {
                        Util.tell(structureLoader.getExecutor(), String.format("There was an error reading BlockData id for index '%s'", index));
                    } else {
                        BlockData bData = id >= 0 && id < palette.length ? palette[id] : null;
                        if(bData != null) {
                            block.setBlockData(bData, false); // false -> no physics
                        } else {
                            Util.tell(structureLoader.getExecutor(), String.format("There was an error reading BlockData for index '%s'", index));
                            block.setType(Material.AIR, false);
                        }
                    }

                    if(!hasExtras) continue;

                    // Block pos - Min Pos
                    Position relative = blockPosition.copy().subtract(structureLoader.getMinPosition());
                    Position fileCoord = structureLoader.getBlockTraversalOrder().inverseRotate(relative, structureLoader.getRotation(), structureLoader.getStructureFile().getXSize(), structureLoader.getStructureFile().getZSize());
                    String positionKey = fileCoord.separatedByComma();

                    // the block left as it was may not match the saved block state; its entities are still placed
                    if(blockRead && tileEntitiesNode.get(positionKey) instanceof ObjectNode tileEntity) {
                        loadBlockState(block, tileEntity, positionKey);
                    }

                    List<PendingEntity> waiting = pendingByKey.remove(positionKey);
                    if (waiting != null) {
                        for (PendingEntity pending : waiting) {
                            if (pending.ownKey.equals(positionKey)) {
                                pending.location = entityLocation(block.getLocation(), pending.node);
                            }
                            if (--pending.remaining == 0) spawn(pending);
                        }
                    }
                }

                looped += structureLoader.getBatchSize();
            }
        };
        // what was placed stays; the history still records it, so a terminated paste or undo can be undone (again)
        job.setTerminator(() -> {
            runnable.cancel();
            running = false;
            informIgnoreSilent(String.format("&c%s '%s' was terminated at %.1f%%; what was placed stays.",
                    undo ? "Undoing" : "Pasting", structureLoader.getStructureFile().getFile().getName(), job.getProgress()*100));
            updateHistoryFile();
        });
        runnable.runTaskTimer(Structra.getInstance(), structureLoader.getDelayTicks(), structureLoader.getPeriodTicks());
    }

    /**
     * Execute with no complete task.
     * @since 1.0-SNAPSHOT
     */
    public void execute() {
        execute(() -> {});
    }

    private List<PendingEntity> collectPendingEntities(ObjectNode entitiesNode) {
        List<PendingEntity> pendingEntities = new ArrayList<>();
        StructureFile file = structureLoader.getStructureFile();
        boolean history = file.isHistoryFile();
        for (Map.Entry<String, JsonNode> entry : entitiesNode.properties()) {
            if (!(entry.getValue() instanceof ArrayNode entityList)) continue;
            String ownKey = entry.getKey();
            Position own = parseKey(ownKey);

            for (JsonNode entityJNode : entityList) {
                if (!(entityJNode instanceof ObjectNode entityNode)) continue;
                if (!(entityNode.get("Type") instanceof TextNode typeNode)) continue;

                String type = typeNode.asText();
                if (!structureLoader.getEntityOptions().allows(EntityCategory.of(type))) continue;

                IEntityHandler<Entity> handler = EntityService.getHandler(type);
                if (handler == null) continue;

                UUID originalId = null;
                if (history) {
                    originalId = parseUuid(entityNode.get("UUID"));
                    if (originalId == null) continue;
                }

                Set<String> dependencies = new LinkedHashSet<>();
                dependencies.add(ownKey);
                if (own != null) {
                    for (Position offset : handler.blockDependencies(entityNode)) {
                        Position dependency = own.copy().add(offset);
                        if (dependency.getX() < 0 || dependency.getX() >= file.getXSize()) continue;
                        if (dependency.getY() < 0 || dependency.getY() >= file.getYSize()) continue;
                        if (dependency.getZ() < 0 || dependency.getZ() >= file.getZSize()) continue;
                        dependencies.add(dependency.separatedByComma());
                    }
                }
                pendingEntities.add(new PendingEntity(handler, entityNode, ownKey, dependencies, originalId));
            }
        }
        return pendingEntities;
    }

    private static @Nullable UUID parseUuid(@Nullable JsonNode node) {
        if (!(node instanceof TextNode textNode)) return null;
        try {
            return UUID.fromString(textNode.asText());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static @Nullable Method findIsEntitiesLoaded() {
        try {
            return Chunk.class.getMethod("isEntitiesLoaded");
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /** Whether the entities of the chunk at the location are loaded. Assumes so where the API cannot tell (1.17). */
    private static boolean entitiesLoaded(Location location) {
        if (IS_ENTITIES_LOADED == null) return true;
        try {
            return (boolean) IS_ENTITIES_LOADED.invoke(location.getChunk());
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    private static Position parseKey(String key) {
        String[] parts = key.split(",");
        if (parts.length != 3) return null;
        try {
            return new Position(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Location entityLocation(Location blockLocation, ObjectNode entityNode) {
        Location location = blockLocation.clone();
        if (entityNode.get("Offset") instanceof ObjectNode offsetNode) {
            double ox = offsetNode.path("x").asDouble();
            double oy = offsetNode.path("y").asDouble();
            double oz = offsetNode.path("z").asDouble();

            double rotatedX = ox;
            double rotatedZ = oz;
            switch (structureLoader.getRotation()) {
                case CW_90  -> { rotatedX = 1.0 - oz; rotatedZ = ox; }
                case CW_180 -> { rotatedX = 1.0 - ox; rotatedZ = 1.0 - oz; }
                case CW_270 -> { rotatedX = oz; rotatedZ = 1.0 - ox; }
            }
            location.add(rotatedX, oy, rotatedZ);
        }
        if (entityNode.get("Yaw") instanceof NumericNode yawNode) {
            float yaw = (float) yawNode.asDouble();
            float addAngle = switch (structureLoader.getRotation()) {
                case CW_90  -> 90f;
                case CW_180 -> 180f;
                case CW_270 -> 270f;
                default     -> 0f;
            };
            location.setYaw(Location.normalizeYaw(yaw + addAngle));
        }
        if (entityNode.get("Pitch") instanceof NumericNode pitchNode) location.setPitch((float) pitchNode.asDouble());
        return location;
    }

    private ObjectNode rotatedNode(ObjectNode entityNode) {
        Rotation rotation = structureLoader.getRotation();
        if (rotation == Rotation.NONE || !(entityNode.get("AttachedFace") instanceof TextNode faceNode)) return entityNode;
        try {
            BlockFace attachedFace = BlockFace.valueOf(faceNode.asText());
            ObjectNode copy = entityNode.deepCopy();
            copy.put("AttachedFace", rotateFacing(attachedFace, rotation).name());
            if (entityNode.get("Rotation") instanceof TextNode itemRotationNode) {
                copy.put("Rotation", rotateItemRotation(itemRotationNode.asText(), attachedFace, holdsMap(entityNode), rotation));
            }
            return copy;
        } catch (IllegalArgumentException e) {
            return entityNode;
        }
    }

    /**
     * The item of a frame on a floor or ceiling points in a world direction, so it turns with the structure; on a wall
     * it turns with the wall and keeps its rotation. A rotation step is 45 degrees, but 90 degrees for a map, which the
     * game draws with {@code rotation % 4}. Seen from the front, a ceiling frame turns the other way than a floor frame.
     *
     * @param itemRotation  the saved {@link org.bukkit.Rotation} name; returned unchanged if it is not one
     * @param attachedFace  the saved face the frame is attached to (DOWN: on a floor)
     */
    static String rotateItemRotation(String itemRotation, BlockFace attachedFace, boolean map, Rotation rotation) {
        if (attachedFace != BlockFace.DOWN && attachedFace != BlockFace.UP) return itemRotation;
        org.bukkit.Rotation[] values = org.bukkit.Rotation.values();
        int current;
        try {
            current = org.bukkit.Rotation.valueOf(itemRotation).ordinal();
        } catch (IllegalArgumentException e) {
            return itemRotation;
        }
        int quarterTurns = switch (rotation) {
            case NONE   -> 0;
            case CW_90  -> 1;
            case CW_180 -> 2;
            case CW_270 -> 3;
        };
        int steps = quarterTurns * (map ? 1 : 2);
        if (attachedFace == BlockFace.UP) steps = -steps;
        return values[Math.floorMod(current + steps, values.length)].name();
    }

    private static boolean holdsMap(ObjectNode entityNode) {
        if (!(entityNode.get("Item") instanceof TextNode itemNode)) return false;
        try {
            return JsonHelper.deserializeItemStack(itemNode).getType() == Material.FILLED_MAP;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void loadBlockState(Block block, ObjectNode tileEntity, String positionKey) {
        BlockState blockState = block.getState();
        IStateHandler<BlockState> handler = StateService.getHandler(blockState);
        if (handler == null) return;
        try {
            handler.loadTo(blockState, tileEntity);
        } catch (RuntimeException e) {
            // one block state must not stop the paste: the batch would repeat every period and never finish
            Structra.getInstance().getLogger().log(Level.WARNING, "Failed to load %s at %s".formatted(handler.name(), positionKey), e);
        }
    }

    private void spawn(PendingEntity pending) {
        pending.remaining = 0;
        if (pending.location == null) return;
        if (pending.originalId != null) {
            if (Bukkit.getEntity(pending.originalId) != null) return;
            if (pending.node.get("HistoryTag") instanceof TextNode tagNode && Structra.getInstance().getUndoneHistories().contains(tagNode.asText())) return;
            if (!entitiesLoaded(pending.location)) return;
        }

        Entity entitySpawned;
        try {
            entitySpawned = pending.handler.spawnAndLoad(pending.location, rotatedNode(pending.node));
        } catch (RuntimeException e) {
            // one entity must not stop the paste: the batch would repeat, or the last one would never finish
            Structra.getInstance().getLogger().log(Level.WARNING, "Failed to spawn %s at %s".formatted(pending.node.path("Type").asText("?"), pending.ownKey), e);
            return;
        }
        if (entitySpawned == null) return;

        entityCount++;
        spawnedEntities.add(entitySpawned.getUniqueId());

        if (pending.originalId != null) {
            restoredEntities.put(pending.originalId.toString(), entitySpawned.getUniqueId());
            if (pending.node.get("HistoryTag") instanceof TextNode tagNode) {
                entitySpawned.getPersistentDataContainer().set(HISTORY_TAG, PersistentDataType.STRING, tagNode.asText());
            } else {
                entitySpawned.getPersistentDataContainer().remove(HISTORY_TAG);
            }
        } else if (structureLoader.getHistoryName() != null) {
            entitySpawned.getPersistentDataContainer().set(HISTORY_TAG, PersistentDataType.STRING, structureLoader.getHistoryName());
        } else {
            entitySpawned.getPersistentDataContainer().remove(HISTORY_TAG);
        }
    }

    private String historyFileName() {
        String name = structureLoader.getStructureFile().getFile().getName();
        return name.substring(0, name.length() - Structra.FILE_EXTENSION.length());
    }

    /**
     * Brings the history up to date with the world as the paste starts: the history writer collected the area's
     * entities when it started, and the paste starts only when it is done.
     */
    private void collectHistoryChanges() {
        Set<UUID> saved = structureLoader.getHistoryEntityIds();
        if (saved == null) return;
        for (UUID id : saved) {
            if (Bukkit.getEntity(id) == null) goneHistoryEntities.add(id.toString());
        }

        World world = structureLoader.getOriginWorld();
        Position min = structureLoader.getMinPosition();
        Position max = structureLoader.getMaxPosition();
        BoundingBox area = BoundingBox.of(min.toLocation(world), max.copy().add(new Position(1, 1, 1)).toLocation(world));
        Collection<Entity> entered = world.getNearbyEntities(area, e -> !saved.contains(e.getUniqueId())
                && EntityOptions.ALL.allows(EntityCategory.of(e.getType().name())));
        for (Entity entity : entered) {
            Position blockPosition = Position.fromLocation(entity.getLocation(), false);
            Position relative = blockPosition.copy().subtract(min);
            if (relative.getX() < 0 || relative.getY() < 0 || relative.getZ() < 0) continue;
            if (blockPosition.getX() > max.getX() || blockPosition.getY() > max.getY() || blockPosition.getZ() > max.getZ()) continue;

            ObjectNode node = StructureWriteTask.entityNode(entity, blockPosition.toLocation(world), true);
            if (node != null) lateHistoryEntities.computeIfAbsent(relative.separatedByComma(), k -> new ArrayList<>()).add(node);
        }
    }

    /**
     * The last write of the history file this paste uses, then its lock is released.
     * A paste with history adds the UUIDs it spawned ("SpawnedEntities") and the changes found by
     * {@link #collectHistoryChanges()}. An undo points the restored entities' "UUID" to their new UUIDs, so undoing
     * the same history again finds them alive and does not restore them twice.
     */
    private void updateHistoryFile() {
        String lock = lockedHistory;
        if (lock == null) return;

        File file;
        Consumer<ObjectNode> change;
        if (structureLoader.getStructureFile().isHistoryFile()) {
            file = structureLoader.getStructureFile().getFile();
            Map<String, UUID> restored = new HashMap<>(restoredEntities);
            change = restored.isEmpty() ? null : root -> applyRestored(root, restored);
        } else {
            file = new File(Structra.getInstance().getHistoryFolder(), lock + Structra.FILE_EXTENSION);
            List<UUID> spawned = new ArrayList<>(spawnedEntities);
            Set<String> gone = new HashSet<>(goneHistoryEntities);
            Map<String, List<ObjectNode>> late = new LinkedHashMap<>(lateHistoryEntities);
            change = root -> applyPasteChanges(root, spawned, gone, late);
        }
        if (change == null || !file.exists()) {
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

    private static void applyPasteChanges(ObjectNode root, List<UUID> spawned, Set<String> gone, Map<String, List<ObjectNode>> late) {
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

    private static void applyRestored(ObjectNode root, Map<String, UUID> restored) {
        if (!(root.get("Entities") instanceof ObjectNode entitiesNode)) return;
        for (JsonNode entityList : entitiesNode) {
            for (JsonNode entityNode : entityList) {
                if (!(entityNode instanceof ObjectNode entityObject)) continue;
                UUID newId = restored.get(entityObject.path("UUID").asText());
                if (newId != null) entityObject.put("UUID", newId.toString());
            }
        }
    }

    private BlockData @NotNull [] resolvePalette() {
        ObjectNode paletteNode = structureLoader.getStructureFile().getPaletteNode();
        int maxId = -1;
        for (Map.Entry<String, JsonNode> entry : paletteNode.properties()) {
            if (entry.getValue().isInt()) maxId = Math.max(maxId, entry.getValue().asInt());
        }

        maxId = Math.min(maxId, Short.MAX_VALUE);
        BlockData[] palette = new BlockData[maxId + 1];
        for (Map.Entry<String, JsonNode> entry : paletteNode.properties()) {
            if (!entry.getValue().isInt()) continue;
            int id = entry.getValue().asInt();
            if (id < 0 || id > maxId || palette[id] != null) continue;
            try {
                BlockData data = Bukkit.createBlockData(entry.getKey());
                rotateBlockData(data, structureLoader.getRotation());
                palette[id] = data;
            } catch (IllegalArgumentException ignored) {}
        }
        return palette;
    }

    private void rotateBlockData(BlockData data, Rotation rotation) {
        if (rotation == Rotation.NONE) return;
        if (data instanceof Directional d) {
            d.setFacing(rotateFacing(d.getFacing(), rotation));
        } else if (data instanceof Rotatable r) {
            r.setRotation(rotateFacing(r.getRotation(), rotation));
        } else if (data instanceof Orientable o) {
            if (rotation == Rotation.CW_90 || rotation == Rotation.CW_270) {
                if (o.getAxis() == Axis.X) o.setAxis(Axis.Z);
                else if (o.getAxis() == Axis.Z) o.setAxis(Axis.X);
            }
        } else if (data instanceof MultipleFacing f) {
            Set<BlockFace> activeFaces = Set.copyOf(f.getFaces());
            f.getAllowedFaces().forEach(face -> f.setFace(face, false));

            for (BlockFace face : activeFaces) {
                BlockFace rotated = rotateFacing(face, rotation);
                if (f.getAllowedFaces().contains(rotated)) {
                    f.setFace(rotated, true);
                }
            }
        }
    }

    private static BlockFace rotateFacing(BlockFace face, Rotation rotation) {
        return switch (rotation) {
            case NONE   -> face;
            case CW_90  -> rotateCW(face);
            case CW_180 -> rotateCW(rotateCW(face));
            case CW_270 -> rotateCW(rotateCW(rotateCW(face)));
        };
    }
    private static BlockFace rotateCW(BlockFace face) {
        return switch (face) {
            case NORTH            -> BlockFace.EAST;
            case EAST             -> BlockFace.SOUTH;
            case SOUTH            -> BlockFace.WEST;
            case WEST             -> BlockFace.NORTH;
            case NORTH_EAST       -> BlockFace.SOUTH_EAST;
            case SOUTH_EAST       -> BlockFace.SOUTH_WEST;
            case SOUTH_WEST       -> BlockFace.NORTH_WEST;
            case NORTH_WEST       -> BlockFace.NORTH_EAST;
            case NORTH_NORTH_EAST -> BlockFace.EAST_SOUTH_EAST;
            case EAST_SOUTH_EAST  -> BlockFace.SOUTH_SOUTH_WEST;
            case SOUTH_SOUTH_WEST -> BlockFace.WEST_NORTH_WEST;
            case WEST_NORTH_WEST  -> BlockFace.NORTH_NORTH_EAST;
            case NORTH_NORTH_WEST -> BlockFace.EAST_NORTH_EAST;
            case EAST_NORTH_EAST  -> BlockFace.SOUTH_SOUTH_EAST;
            case SOUTH_SOUTH_EAST -> BlockFace.WEST_SOUTH_WEST;
            case WEST_SOUTH_WEST  -> BlockFace.NORTH_NORTH_WEST;
            default -> face;
        };
    }

    public boolean isRunning() {
        return running;
    }
}
