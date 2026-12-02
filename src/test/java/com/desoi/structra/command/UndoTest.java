package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.loader.StructureFile;
import com.desoi.structra.loader.StructureLoader;
import com.desoi.structra.model.BlockTraversalOrder;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.entityhandler.EntityOptions;
import com.desoi.structra.service.Cache;
import com.desoi.structra.testutil.EntityTestWorld;
import com.desoi.structra.testutil.Ticks;
import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

    private static final NamespacedKey HISTORY_TAG = new NamespacedKey("structra", "history");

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
        player.performCommand("structra write sample 1000");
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
        player.performCommand(("structra paste sample 1000 " + String.join(" ", flags)).trim());
        runUntil(() -> finishedPastes() > before);
        boolean history = !Arrays.asList(flags).contains("--skipHistory");
        if (history) runUntil(() -> historyFiles().stream().allMatch(f -> read(f).has("SpawnedEntities")));
    }

    private void undo(String historyName) {
        long before = finishedPastes();
        player.performCommand("structra pasteHistory " + historyName + " 1000");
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
    void historyFileStoresNoEntities() {
        world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        paste();
        assertTrue(read(historyFiles().get(0)).path("Entities").isEmpty());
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
}
