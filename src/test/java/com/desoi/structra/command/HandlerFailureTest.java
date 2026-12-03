package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.history.HistoryFile;
import com.desoi.structra.history.HistoryLocks;
import com.desoi.structra.loader.StructureLoader;
import com.desoi.structra.loader.StructurePasteTask;
import com.desoi.structra.model.BlockTraversalOrder;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.Cache;
import com.desoi.structra.service.entityhandler.EntityService;
import com.desoi.structra.service.entityhandler.IEntityHandler;
import com.desoi.structra.service.statehandler.IStateHandler;
import com.desoi.structra.service.statehandler.StateService;
import com.desoi.structra.testutil.EntityTestWorld;
import com.desoi.structra.testutil.Ticks;
import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A handler that throws, or a block id that cannot be read, must not stop or repeat a write or paste, and the
 * history lock must still be released.
 */
class HandlerFailureTest {

    private ServerMock server;
    private Structra plugin;
    private PlayerMock player;
    private World world;
    private final List<String> messages = new ArrayList<>();

    private Map<Class<?>, IStateHandler<?>> stateHandlers;
    private Map<Class<?>, IStateHandler<?>> resolvedStateHandlers;
    private Map<EntityType, IEntityHandler<?>> entityHandlers;
    private IEntityHandler<?> originalArmorStandHandler;

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(Structra.class);
        world = EntityTestWorld.add(server, "world");
        player = server.addPlayer();
        player.setOp(true);
        player.teleport(new Location(world, 0, 64, 0));
        Cache.getSelections(player).setPosition1(new Position(0, 64, 0, "world"));
        Cache.getSelections(player).setPosition2(new Position(2, 66, 2, "world"));

        stateHandlers = staticMap(StateService.class, "handlers");
        resolvedStateHandlers = staticMap(StateService.class, "resolved");
        entityHandlers = staticMap(EntityService.class, "handlers");
        originalArmorStandHandler = entityHandlers.get(EntityType.ARMOR_STAND);
    }

    @AfterEach
    void tearDown() {
        stateHandlers.remove(BlockState.class);
        resolvedStateHandlers.clear();
        entityHandlers.put(EntityType.ARMOR_STAND, originalArmorStandHandler);
        HistoryLocks.clear();
        MockBukkit.unmock();
    }

    // --- helpers ---

    @SuppressWarnings("unchecked")
    private static <K, V> Map<K, V> staticMap(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return (Map<K, V>) field.get(null);
    }

    /** MockBukkit pastes plain block states (no tile state), so the handler is used for every block. */
    private FailingStateHandler useStateHandler(boolean failSave, boolean failLoad) {
        FailingStateHandler handler = new FailingStateHandler(failSave, failLoad);
        stateHandlers.put(BlockState.class, handler);
        resolvedStateHandlers.clear();
        return handler;
    }

    private void runUntil(BooleanSupplier done) {
        Ticks.runUntil(server, done);
    }

    private void drainMessages() {
        String message;
        while ((message = player.nextMessage()) != null) messages.add(message);
    }

    private long count(String part) {
        drainMessages();
        return messages.stream().filter(m -> m.contains(part)).count();
    }

    private File save(String name) {
        return new File(plugin.getSavesFolder(), name + Structra.FILE_EXTENSION);
    }

    private ObjectNode write(String name) throws IOException {
        player.performCommand("structra write " + name + " -b 1000");
        runUntil(() -> count("Saved '") > 0);
        return (ObjectNode) JsonHelper.OBJECT_MAPPER.readTree(save(name));
    }

    private void paste(String name, String... flags) {
        long before = count("Pasted '");
        player.teleport(new Location(world, 100, 64, 100));
        player.performCommand(("structra paste " + name + " -b 1000 " + String.join(" ", flags)).trim());
        runUntil(() -> count("Pasted '") > before);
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

    private List<Entity> entitiesAt(int blockX, int blockY, int blockZ, EntityType type) {
        return world.getEntities().stream()
                .filter(e -> e.getType() == type)
                .filter(e -> e.getLocation().getBlockX() == blockX && e.getLocation().getBlockY() == blockY && e.getLocation().getBlockZ() == blockZ)
                .toList();
    }

    // --- failing block state handlers ---

    @Test
    void pasteFinishesAndReleasesHistoryWhenABlockStateFailsToLoad() throws IOException {
        world.getBlockAt(1, 64, 1).setType(Material.GLASS);
        world.getBlockAt(2, 66, 2).setType(Material.STONE);
        FailingStateHandler handler = useStateHandler(false, true);
        ObjectNode root = write("blocks");
        assertEquals(27, root.path("TileEntities").size(), "every block has a state: " + root.path("TileEntities"));

        paste("blocks");

        assertEquals(27, handler.loads, "each failing block state is tried once, not every period");
        assertEquals(1, count("Pasted '"));
        assertEquals(Material.GLASS, world.getBlockAt(101, 64, 101).getType());
        assertEquals(Material.STONE, world.getBlockAt(102, 66, 102).getType(), "blocks after the failure are pasted");

        String history = onlyHistoryName();
        runUntil(() -> !HistoryLocks.isLocked(history));
    }

    @Test
    void writeFinishesWithoutTheBlockStateThatFailsToSave() throws IOException {
        world.getBlockAt(1, 64, 1).setType(Material.GLASS);
        world.getBlockAt(2, 66, 2).setType(Material.STONE);
        FailingStateHandler handler = useStateHandler(true, false);

        ObjectNode root = write("blocks");

        assertEquals(27, handler.saves, "each failing block state is tried once, not every period");
        assertTrue(root.path("TileEntities").isEmpty(), root.path("TileEntities").toString());
        assertEquals(27, root.path("BlockData").size(), "every block is still saved");
    }

    // --- failing entity handler ---

    @Test
    void writeSkipsTheEntityThatFailsToSave() throws IOException {
        world.spawnEntity(new Location(world, 1.5, 64, 1.5), EntityType.ARMOR_STAND);
        world.spawnEntity(new Location(world, 1.5, 65, 1.5), EntityType.ZOMBIE);
        entityHandlers.put(EntityType.ARMOR_STAND, new FailingArmorStandHandler());

        ObjectNode root = write("entities");

        String types = root.path("Entities").toString();
        assertFalse(types.contains("ARMOR_STAND"), types);
        assertTrue(types.contains("ZOMBIE"), types);
    }

    @Test
    void pasteWithHistoryStartsWhenAnEnteredEntityFailsToSave() throws IOException {
        write("empty");
        world.spawnEntity(new Location(world, 101.5, 64, 101.5), EntityType.ARMOR_STAND);
        entityHandlers.put(EntityType.ARMOR_STAND, new FailingArmorStandHandler());

        paste("empty");

        String history = onlyHistoryName();
        runUntil(() -> !HistoryLocks.isLocked(history));
    }

    // --- unreadable block id ---

    @Test
    void entitiesOfABlockWithAnUnreadableIdAreStillPasted() throws IOException {
        world.spawnEntity(new Location(world, 1.5, 64, 1.5), EntityType.ARMOR_STAND);
        ObjectNode root = write("sample");
        for (Entity e : new ArrayList<>(world.getEntities())) {
            if (e.getType() != EntityType.PLAYER) e.remove();
        }
        // index of "1,0,1" in a 3x3x3 file: x + y*3 + z*9
        ((ArrayNode) root.get("BlockData")).set(10, "broken");
        JsonHelper.writeAtomically(save("sample"), root);
        world.getBlockAt(101, 64, 101).setType(Material.GLASS);

        paste("sample", "--skipHistory");

        assertEquals(1, count("error reading BlockData id"));
        assertEquals(Material.GLASS, world.getBlockAt(101, 64, 101).getType(), "the unreadable block is left as it was");
        assertEquals(1, entitiesAt(101, 64, 101, EntityType.ARMOR_STAND).size());
    }

    // --- refused undo ---

    @Test
    void undoRefusedByALockedHistoryIsNotReportedAsLoading() throws IOException {
        write("empty");
        paste("empty");
        String history = onlyHistoryName();
        runUntil(() -> !HistoryLocks.isLocked(history));
        drainMessages();
        messages.clear();

        HistoryLocks.lock(history);
        StructurePasteTask task = new StructureLoader(new HistoryFile(new File(plugin.getHistoryFolder(), history + Structra.FILE_EXTENSION)),
                player, 0, 20, 1000, BlockTraversalOrder.DEFAULT).createPasteTask();
        task.execute();

        assertFalse(task.isRunning(), "the command relies on isRunning() to tell a refused undo apart");
        assertEquals(1, count("still being pasted or undone"));
        assertEquals(0, count("Loading History"));
    }

    @Test
    void startedUndoIsReportedAsLoading() throws IOException {
        write("empty");
        paste("empty");
        String history = onlyHistoryName();
        runUntil(() -> !HistoryLocks.isLocked(history));

        player.performCommand("structra pasteHistory " + history + " -b 1000");

        assertEquals(1, count("Loading History"));
    }

    // --- handlers ---

    private static final class FailingStateHandler implements IStateHandler<BlockState> {
        private final boolean failSave;
        private final boolean failLoad;
        private int saves;
        private int loads;

        private FailingStateHandler(boolean failSave, boolean failLoad) {
            this.failSave = failSave;
            this.failLoad = failLoad;
        }

        @Override
        public void save(@NotNull BlockState blockState, @NotNull ObjectNode node) {
            saves++;
            if (failSave) throw new IllegalStateException("test: save fails");
        }

        @Override
        public void loadTo(@NotNull BlockState blockState, ObjectNode node) {
            loads++;
            if (failLoad) throw new IllegalStateException("test: load fails");
        }
    }

    private static final class FailingArmorStandHandler implements IEntityHandler<Entity> {
        @Override
        public void save(@NotNull Entity entity, @NotNull ObjectNode node) {
            throw new IllegalStateException("test: save fails");
        }

        @Override
        public @Nullable Entity spawnAndLoad(Location location, ObjectNode node) {
            return null;
        }
    }
}
