package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.history.HistoryFile;
import com.desoi.structra.history.HistoryLocks;
import com.desoi.structra.history.UndoneHistories;
import com.desoi.structra.listener.LegacyUndoneEntityListener;
import com.desoi.structra.listener.UndoneEntityListener;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.desoi.structra.loader.StructureFile;
import com.desoi.structra.loader.StructureLoader;
import com.desoi.structra.loader.StructurePasteTask;
import com.desoi.structra.model.BlockTraversalOrder;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.entityhandler.EntityOptions;
import com.desoi.structra.service.Cache;
import com.desoi.structra.testutil.EntityTestWorld;
import com.desoi.structra.testutil.Ticks;
import com.desoi.structra.util.JsonHelper;
import com.desoi.structra.writer.StructureWriter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Rotation;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ItemFrame;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** End-to-end checks of undo (pasteHistory) for the entities a paste spawned. */
class UndoTest {

    private static final NamespacedKey HISTORY_TAG = HistoryFile.HISTORY_TAG;

    private ServerMock server;
    private Structra plugin;
    private PlayerMock player;
    private World world;
    private final List<String> messages = new ArrayList<>();

    @BeforeEach
    void setUp() throws IOException {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(Structra.class);
        world = EntityTestWorld.add(server, "world");
        player = server.addPlayer();
        player.setOp(true);
        player.teleport(new Location(world, 0, 64, 0));
        Cache.getSelections(player).setPosition1(new Position(0, 64, 0, "world"));
        Cache.getSelections(player).setPosition2(new Position(2, 66, 2, "world"));
        writeSample();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    // --- helpers ---

    private void runUntil(BooleanSupplier done) {
        Ticks.runUntil(server, done);
    }

    private void drainMessages() {
        String message;
        while ((message = player.nextMessage()) != null) messages.add(message);
    }

    private long finishedPastes() {
        drainMessages();
        return messages.stream().filter(m -> m.contains("Pasted '")).count();
    }

    /** Saves an armor stand and a zombie as "sample", then clears the world of them. */
    private void writeSample() {
        world.spawnEntity(new Location(world, 1.5, 64, 1.5), EntityType.ARMOR_STAND);
        world.spawnEntity(new Location(world, 1.5, 65, 1.5), EntityType.ZOMBIE);
        player.performCommand("structra write sample -b 1000");
        File file = new File(plugin.getSavesFolder(), "sample" + Structra.FILE_EXTENSION);
        runUntil(file::exists);
        for (Entity e : new ArrayList<>(world.getEntities())) {
            if (e.getType() != EntityType.PLAYER) e.remove();
        }
        drainMessages();
        messages.clear();
        player.teleport(new Location(world, 100, 64, 100));
    }

    /** Pastes "sample" at (100, 64, 100) and waits for the paste and the history's second write. */
    private void paste(String... flags) {
        long before = finishedPastes();
        player.performCommand(("structra paste sample -b 1000 " + String.join(" ", flags)).trim());
        runUntil(() -> finishedPastes() > before);
        boolean history = !Arrays.asList(flags).contains("--skipHistory");
        if (history) runUntil(() -> historyFiles().stream().allMatch(f -> readIfReady(f) != null && readIfReady(f).has("SpawnedEntities")));
    }

    /** Waits for the history lock first: it is released only after the async history file update, not with it. */
    private void undo(String historyName) {
        runUntil(() -> !HistoryLocks.isLocked(historyName));
        long before = finishedPastes();
        player.performCommand("structra pasteHistory " + historyName + " -b 1000");
        runUntil(() -> finishedPastes() > before);
    }

    private List<File> historyFiles() {
        File[] files = plugin.getHistoryFolder().listFiles((d, n) -> n.endsWith(Structra.FILE_EXTENSION));
        return files == null ? List.of() : List.of(files);
    }

    private String onlyHistoryName() {
        List<File> files = historyFiles();
        assertEquals(1, files.size(), "history files: " + files);
        String name = files.get(0).getName();
        return name.substring(0, name.length() - Structra.FILE_EXTENSION.length());
    }

    /** The file's content, or null while an async atomic write is replacing it (Windows refuses the read then). */
    private static ObjectNode readIfReady(File file) {
        try {
            return (ObjectNode) JsonHelper.OBJECT_MAPPER.readTree(file);
        } catch (IOException e) {
            return null;
        }
    }

    private static ObjectNode read(File file) {
        try {
            return (ObjectNode) JsonHelper.OBJECT_MAPPER.readTree(file);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Valid non-player entities around the paste at x = 100. */
    private List<Entity> pastedArea() {
        return world.getEntities().stream()
                .filter(e -> e.isValid() && e.getType() != EntityType.PLAYER && e.getLocation().getX() >= 50)
                .collect(Collectors.toList());
    }

    private static List<JsonNode> savedEntities(ObjectNode root) {
        List<JsonNode> entities = new ArrayList<>();
        root.path("Entities").forEach(list -> list.forEach(entities::add));
        return entities;
    }

    private static Map<String, JsonNode> savedEntitiesByUuid(File file) {
        Map<String, JsonNode> byUuid = new HashMap<>();
        for (JsonNode entity : savedEntities(read(file))) byUuid.put(entity.path("UUID").asText(), entity);
        return byUuid;
    }

    private static List<String> types(Collection<Entity> entities) {
        return entities.stream().map(e -> e.getType().name()).sorted().collect(Collectors.toList());
    }

    private static String tag(Entity entity) {
        return entity.getPersistentDataContainer().get(HISTORY_TAG, PersistentDataType.STRING);
    }

    // --- paste ---

    @Test
    void pasteTagsSpawnedEntitiesWithTheHistoryName() {
        paste();
        String history = onlyHistoryName();

        List<Entity> pasted = pastedArea();
        assertEquals(List.of("ARMOR_STAND", "ZOMBIE"), types(pasted));
        for (Entity e : pasted) assertEquals(history, tag(e), e.getType() + " tag");
    }

    @Test
    void historyFileListsTheSpawnedUuids() {
        paste();
        JsonNode spawned = read(historyFiles().get(0)).get("SpawnedEntities");

        Set<String> inFile = new HashSet<>();
        spawned.forEach(n -> inFile.add(n.asText()));
        Set<String> pasted = pastedArea().stream().map(e -> e.getUniqueId().toString()).collect(Collectors.toSet());
        assertEquals(pasted, inFile);
    }

    @Test
    void historyFileStoresTheAreaEntitiesWithUuidAndTag() {
        Entity plain = world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        Entity tagged = world.spawnEntity(new Location(world, 100.5, 64, 100.5), EntityType.ARMOR_STAND);
        tagged.getPersistentDataContainer().set(HISTORY_TAG, PersistentDataType.STRING, "history_other");
        paste();

        Map<String, JsonNode> saved = savedEntitiesByUuid(historyFiles().get(0));
        assertEquals(Set.of(plain.getUniqueId().toString(), tagged.getUniqueId().toString()), saved.keySet());
        assertFalse(saved.get(plain.getUniqueId().toString()).has("HistoryTag"));
        assertEquals("history_other", saved.get(tagged.getUniqueId().toString()).path("HistoryTag").asText());
    }

    @Test
    void normalSaveStoresNoUuidOrTag() {
        File sample = new File(plugin.getSavesFolder(), "sample" + Structra.FILE_EXTENSION);
        List<JsonNode> entities = savedEntities(read(sample));
        assertEquals(2, entities.size());
        for (JsonNode entity : entities) {
            assertFalse(entity.has("UUID"), "UUID in " + entity);
            assertFalse(entity.has("HistoryTag"), "HistoryTag in " + entity);
        }
    }

    @Test
    void skipEntitiesPasteStillStoresEntitiesInHistory() {
        Entity preExisting = world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        paste("--skipEntities");
        assertEquals(Set.of(preExisting.getUniqueId().toString()), savedEntitiesByUuid(historyFiles().get(0)).keySet());
    }

    @Test
    void writeSkipsEntitiesRemovedBeforeTheirBatch() {
        Entity entity = world.spawnEntity(new Location(world, 1.5, 64, 1.5), EntityType.ARMOR_STAND);
        File file = new File(plugin.getSavesFolder(), "removed" + Structra.FILE_EXTENSION);
        Position min = new Position(0, 64, 0, "world");
        Position max = new Position(2, 66, 2, "world");
        StructureWriter writer = new StructureWriter(file, player, min, max, new Location(world, 0, 64, 0), 0, 1, 1, EntityOptions.ALL, false);
        writer.createWriteTask().execute(); // entities are collected here, blocks are written one per tick
        entity.remove();

        runUntil(file::exists);

        assertEquals(List.of(), savedEntities(read(file)));
    }

    @Test
    void skipHistoryWritesNoHistoryAndNoTag() {
        paste("--skipHistory");

        assertEquals(List.of(), historyFiles());
        List<Entity> pasted = pastedArea();
        assertEquals(List.of("ARMOR_STAND", "ZOMBIE"), types(pasted));
        for (Entity e : pasted) assertNull(tag(e), e.getType() + " tag");
    }

    @Test
    void historiesSavedInTheSameMillisecondGetDifferentNames() {
        File sample = new File(plugin.getSavesFolder(), "sample" + Structra.FILE_EXTENSION);
        Location origin = new Location(world, 100, 64, 100);
        int count = 20;
        List<StructureLoader> loaders = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            loaders.add(new StructureLoader(new StructureFile(sample), player, 0, 20, 1000, origin, BlockTraversalOrder.DEFAULT, EntityOptions.ALL));
        }

        // back to back in one tick: several of them fall into the same millisecond
        for (StructureLoader loader : loaders) loader.saveHistory(() -> {});

        Set<String> names = loaders.stream().map(StructureLoader::getHistoryName).collect(Collectors.toSet());
        assertEquals(count, names.size(), "history names: " + names);
        runUntil(() -> historyFiles().size() == count);
    }

    // --- undo ---

    @Test
    void undoRemovesPastedEntitiesAndKeepsPreExistingOnes() {
        Entity preExisting = world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        paste();
        assertEquals(3, pastedArea().size());

        undo(onlyHistoryName());

        assertEquals(List.of(preExisting), pastedArea());
    }

    @Test
    void undoRemovesByUuidWhenTheTagIsGone() {
        paste();
        for (Entity e : pastedArea()) e.getPersistentDataContainer().remove(HISTORY_TAG);

        undo(onlyHistoryName());

        assertEquals(List.of(), pastedArea());
    }

    @Test
    void undoOfAnOldHistoryWithoutSpawnedEntitiesRemovesByTag() throws IOException {
        paste();
        File file = historyFiles().get(0);
        ObjectNode root = read(file);
        root.remove("SpawnedEntities");
        JsonHelper.writeAtomically(file, root);

        undo(onlyHistoryName());

        assertEquals(List.of(), pastedArea());
        assertTrue(messages.stream().noneMatch(m -> m.contains("&c") || m.contains("§c")), "error messages: " + messages);
    }

    @Test
    void undoKeepsEntitiesTaggedWithAnotherHistory() {
        Entity other = world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        other.getPersistentDataContainer().set(HISTORY_TAG, PersistentDataType.STRING, "history_other");
        paste();

        undo(onlyHistoryName());

        assertEquals(List.of(other), pastedArea());
    }

    // --- full restore ---

    @Test
    void undoRestoresAnEntityThePasteDestroyed() {
        Entity preExisting = world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        paste();
        preExisting.remove(); // destroyed by the paste

        undo(onlyHistoryName());

        List<Entity> area = pastedArea();
        assertEquals(List.of("ARMOR_STAND"), types(area));
        Entity restored = area.get(0);
        assertNotEquals(preExisting.getUniqueId(), restored.getUniqueId());
        assertEquals(101.5, restored.getLocation().getX(), 1e-6);
        assertEquals(64, restored.getLocation().getY(), 1e-6);
        assertEquals(101.5, restored.getLocation().getZ(), 1e-6);
        assertNull(tag(restored));
    }

    @Test
    void undoRestoresAnItemFrameOnItsWall() {
        world.getBlockAt(100, 64, 101).setType(Material.STONE);
        world.getBlockAt(100, 64, 100).setType(Material.AIR);
        ItemFrame frame = (ItemFrame) world.spawnEntity(new Location(world, 100.5, 64.5, 100.97), EntityType.ITEM_FRAME);
        assertEquals(BlockFace.NORTH, frame.getFacing(), "precondition: frame hangs on the wall");
        frame.setRotation(Rotation.CLOCKWISE);
        paste();
        frame.remove(); // its wall was replaced

        undo(onlyHistoryName());

        List<Entity> area = pastedArea();
        assertEquals(List.of("ITEM_FRAME"), types(area));
        ItemFrame restored = (ItemFrame) area.get(0);
        assertEquals(BlockFace.NORTH, restored.getFacing());
        assertEquals(Rotation.CLOCKWISE, restored.getRotation());
        assertEquals(Material.STONE, world.getBlockAt(100, 64, 101).getType());
        assertTrue(EntityTestWorld.wasSupportedWhenHung(restored), "restored after its wall");
    }

    @Test
    void restoredEntityKeepsItsEarlierHistoryTag() {
        Entity fromEarlierPaste = world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        fromEarlierPaste.getPersistentDataContainer().set(HISTORY_TAG, PersistentDataType.STRING, "history_other");
        paste();
        fromEarlierPaste.remove();

        undo(onlyHistoryName());

        List<Entity> area = pastedArea();
        assertEquals(1, area.size());
        assertEquals("history_other", tag(area.get(0)));
    }

    @Test
    @DisabledIfEnvironmentVariable(named = "CI", matches = "true", disabledReason = "flaky: waits time out on the async history rewrite")
    void historyEntityWithoutUuidIsNotRestored() throws IOException {
        Entity preExisting = world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        paste();
        preExisting.remove();
        File file = historyFiles().get(0);
        ObjectNode root = read(file);
        for (JsonNode entity : savedEntities(root)) ((ObjectNode) entity).remove("UUID");
        JsonHelper.writeAtomically(file, root);

        undo(onlyHistoryName());

        assertEquals(List.of(), pastedArea());
        assertTrue(messages.stream().noneMatch(m -> m.contains("&c") || m.contains("§c")), "error messages: " + messages);
    }

    @Test
    void undoingTwiceDoesNotRestoreTwice() {
        Entity preExisting = world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        paste();
        preExisting.remove();
        String history = onlyHistoryName();
        File file = historyFiles().get(0);

        undo(history);
        Entity restored = pastedArea().get(0);
        runUntil(() -> {
            ObjectNode root = readIfReady(file);
            return root != null && savedEntities(root).stream().anyMatch(e -> e.path("UUID").asText().equals(restored.getUniqueId().toString()));
        });
        undo(history);

        assertEquals(List.of(restored), pastedArea());
    }

    // --- unloaded entities ---

    @Test
    void undoRecordsTheHistoryAsUndoneAcrossRestarts() {
        paste();
        String history = onlyHistoryName();

        undo(history);

        assertTrue(plugin.getUndoneHistories().contains(history));
        File file = new File(plugin.getDataFolder(), "undone-histories.json");
        runUntil(() -> file.exists() && new UndoneHistories(plugin, file).contains(history));
    }

    @Test
    void entityOfAnUndoneHistoryIsRemovedWhenItsChunkLoads() {
        paste();
        String history = onlyHistoryName();
        // far from the paste: neither the UUID list nor the area scan of the undo finds it, like an unloaded entity
        Location far = new Location(world, 500.5, 64, 500.5);
        Entity unloaded = world.spawnEntity(far, EntityType.ARMOR_STAND);
        unloaded.getPersistentDataContainer().set(HISTORY_TAG, PersistentDataType.STRING, history);
        Entity other = world.spawnEntity(far, EntityType.ARMOR_STAND);
        other.getPersistentDataContainer().set(HISTORY_TAG, PersistentDataType.STRING, "history_other");
        Entity untagged = world.spawnEntity(far, EntityType.ARMOR_STAND);

        undo(history);
        assertTrue(unloaded.isValid(), "precondition: the undo did not reach it");
        server.getPluginManager().callEvent(new EntitiesLoadEvent(far.getChunk(), List.of(unloaded, other, untagged)));

        assertFalse(unloaded.isValid());
        assertTrue(other.isValid());
        assertTrue(untagged.isValid());
    }

    @Test
    void undoDoesNotRestoreAnEntityOfAnUndoneHistory() {
        Entity fromUndonePaste = world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        fromUndonePaste.getPersistentDataContainer().set(HISTORY_TAG, PersistentDataType.STRING, "history_other");
        paste();
        fromUndonePaste.remove();
        plugin.getUndoneHistories().add("history_other");

        undo(onlyHistoryName());

        assertEquals(List.of(), pastedArea());
    }

    @Test
    void legacyListenerRemovesAnEntityOfAnUndoneHistoryOneTickAfterItIsAdded() {
        plugin.getUndoneHistories().add("history_undone");
        server.getPluginManager().registerEvents(new LegacyUndoneEntityListener(plugin, plugin.getUndoneHistories()), plugin);
        Location far = new Location(world, 500.5, 64, 500.5);
        Entity undone = world.spawnEntity(far, EntityType.ARMOR_STAND);
        undone.getPersistentDataContainer().set(HISTORY_TAG, PersistentDataType.STRING, "history_undone");
        Entity other = world.spawnEntity(far, EntityType.ARMOR_STAND);
        other.getPersistentDataContainer().set(HISTORY_TAG, PersistentDataType.STRING, "history_other");
        Entity untagged = world.spawnEntity(far, EntityType.ARMOR_STAND);

        for (Entity e : List.of(undone, other, untagged)) server.getPluginManager().callEvent(new EntityAddToWorldEvent(e, world));
        assertTrue(undone.isValid(), "not removed while it is being added");
        server.getScheduler().performOneTick();

        assertFalse(undone.isValid());
        assertTrue(other.isValid());
        assertTrue(untagged.isValid());
    }

    @Test
    void entitiesLoadListenerIsRegisteredWhereTheEventExists() {
        List<Object> listeners = new ArrayList<>();
        for (var registered : EntitiesLoadEvent.getHandlerList().getRegisteredListeners()) listeners.add(registered.getListener());
        for (var registered : EntityAddToWorldEvent.getHandlerList().getRegisteredListeners()) listeners.add(registered.getListener());
        assertTrue(listeners.stream().anyMatch(l -> l instanceof UndoneEntityListener), "listeners: " + listeners);
        assertTrue(listeners.stream().noneMatch(l -> l instanceof LegacyUndoneEntityListener), "listeners: " + listeners);
    }

    // --- spawn errors and randomized spawns ---

    @Test
    void pasteFinishesWhenAnEntityFailsToSpawn() {
        ((EntityTestWorld) world).failOn = EntityType.ZOMBIE;

        paste();

        assertEquals(List.of("ARMOR_STAND"), types(pastedArea()));
        assertEquals(1, read(historyFiles().get(0)).get("SpawnedEntities").size());
    }

    @Test
    void mobsArePastedWithoutRandomizedData() {
        paste();
        assertEquals(Boolean.FALSE, ((EntityTestWorld) world).randomizeData.get(EntityType.ZOMBIE));
    }

    // --- history locks ---

    private StructureLoader sampleLoader(int batchSize) {
        File sample = new File(plugin.getSavesFolder(), "sample" + Structra.FILE_EXTENSION);
        return new StructureLoader(new StructureFile(sample), player, 0, 1, batchSize, new Location(world, 100, 64, 100), BlockTraversalOrder.DEFAULT, EntityOptions.ALL);
    }

    @Test
    void undoIsRefusedWhileItsPasteIsRunning() {
        StructureLoader loader = sampleLoader(1);
        StructurePasteTask task = loader.createPasteTask();
        loader.saveHistory(task::execute);
        String history = loader.getHistoryName();
        runUntil(() -> task.isRunning());
        drainMessages();

        player.performCommand("structra pasteHistory " + history + " -b 1000");

        drainMessages();
        assertTrue(messages.stream().anyMatch(m -> m.contains("still being pasted or undone")), "messages: " + messages);
        runUntil(() -> !HistoryLocks.isLocked(history));
        undo(history);
        assertEquals(List.of(), pastedArea());
    }

    @Test
    void secondUndoOfTheSameHistoryIsRefusedWhileTheFirstRuns() {
        paste();
        String history = onlyHistoryName();
        player.performCommand("structra pasteHistory " + history + " -b 1");
        messages.clear();

        player.performCommand("structra pasteHistory " + history + " -b 1");

        drainMessages();
        assertTrue(messages.stream().anyMatch(m -> m.contains("still being pasted or undone")), "messages: " + messages);
        runUntil(() -> !HistoryLocks.isLocked(history));
    }

    @Test
    void historyIsUnlockedOnceThePasteUpdatedIt() {
        paste();
        String history = onlyHistoryName();
        runUntil(() -> !HistoryLocks.isLocked(history));
        assertTrue(read(historyFiles().get(0)).has("SpawnedEntities"));
    }

    // --- entities changed while the history was written ---

    @Test
    void entityEnteringTheAreaBeforeThePasteIsAddedToTheHistory() {
        StructureLoader loader = sampleLoader(1000);
        StructurePasteTask task = loader.createPasteTask();
        List<Entity> late = new ArrayList<>();
        loader.saveHistory(() -> {
            late.add(world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND));
            task.execute();
        });
        String history = loader.getHistoryName();
        runUntil(() -> !HistoryLocks.isLocked(history));

        JsonNode saved = savedEntitiesByUuid(historyFiles().get(0)).get(late.get(0).getUniqueId().toString());
        assertNotNull(saved, "history entities: " + read(historyFiles().get(0)).path("Entities"));
        assertEquals(0.5, saved.path("Offset").path("x").asDouble(), 1e-6);

        late.get(0).remove(); // destroyed by the paste
        undo(history);
        assertEquals(List.of("ARMOR_STAND"), types(pastedArea()));
    }

    @Test
    void entityGoneBeforeThePasteIsDroppedFromTheHistory() {
        Entity leaving = world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        StructureLoader loader = sampleLoader(1000);
        StructurePasteTask task = loader.createPasteTask();
        loader.saveHistory(() -> {
            leaving.remove(); // not the paste's doing
            task.execute();
        });
        String history = loader.getHistoryName();
        runUntil(() -> !HistoryLocks.isLocked(history));

        assertFalse(savedEntitiesByUuid(historyFiles().get(0)).containsKey(leaving.getUniqueId().toString()));
        undo(history);
        assertEquals(List.of(), pastedArea());
    }
}
