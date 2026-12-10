package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.history.HistoryLocks;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.Cache;
import com.desoi.structra.task.RunningTask;
import com.desoi.structra.task.RunningTasks;
import com.desoi.structra.testutil.EntityTestWorld;
import com.desoi.structra.testutil.Ticks;
import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.JsonNode;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/** End-to-end checks of /structra clear on the selection (0, 64, 0) to (2, 66, 2), filled with stone. */
class ClearCommandTest {

    private static final int BLOCKS = 27;

    private ServerMock server;
    private Structra plugin;
    private PlayerMock player;
    private World world;
    private final List<String> messages = new ArrayList<>();

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(Structra.class);
        world = EntityTestWorld.add(server, "world");
        player = server.addPlayer();
        player.setOp(true);
        player.teleport(new Location(world, 100, 64, 100));
        Cache.getSelections(player).setPosition1(new Position(2, 66, 2, "world"));
        Cache.getSelections(player).setPosition2(new Position(0, 64, 0, "world"));
        for (int x = -1; x <= 3; x++) for (int y = 63; y <= 67; y++) for (int z = -1; z <= 3; z++) {
            world.getBlockAt(x, y, z).setType(Material.STONE);
        }
        drain();
        messages.clear();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    // --- helpers ---

    private void runUntil(BooleanSupplier done) {
        Ticks.runUntil(server, done);
    }

    private void drain() {
        String message;
        while ((message = player.nextMessage()) != null) messages.add(ChatColor.stripColor(message));
    }

    private boolean said(String text) {
        drain();
        return messages.stream().anyMatch(m -> m != null && m.contains(text));
    }

    private long count(String text) {
        drain();
        return messages.stream().filter(m -> m != null && m.contains(text)).count();
    }

    /** Runs the command and waits until it reports the clear done and its history (if any) is written. */
    private void clear(String flags) {
        long before = count("Cleared '");
        player.performCommand(("structra clear " + flags).trim());
        runUntil(() -> count("Cleared '") > before);
        runUntil(() -> RunningTasks.all().isEmpty() && historyFiles().stream().allMatch(f -> !HistoryLocks.isLocked(name(f))));
    }

    private void undo(String historyName) {
        long before = count("Pasted '");
        player.performCommand("structra pasteHistory " + historyName + " -b 1000");
        runUntil(() -> count("Pasted '") > before);
    }

    private List<File> historyFiles() {
        File[] files = plugin.getHistoryFolder().listFiles((d, n) -> n.endsWith(Structra.FILE_EXTENSION));
        return files == null ? List.of() : List.of(files);
    }

    private static String name(File file) {
        String name = file.getName();
        return name.substring(0, name.length() - Structra.FILE_EXTENSION.length());
    }

    private String onlyHistoryName() {
        List<File> files = historyFiles();
        assertEquals(1, files.size(), "history files: " + files);
        return name(files.get(0));
    }

    private RunningTask onlyTask() {
        List<RunningTask> tasks = RunningTasks.all();
        assertEquals(1, tasks.size(), "running tasks");
        return tasks.get(0);
    }

    private int stonesInArea() {
        int count = 0;
        for (int x = 0; x <= 2; x++) for (int y = 64; y <= 66; y++) for (int z = 0; z <= 2; z++) {
            if (world.getBlockAt(x, y, z).getType() == Material.STONE) count++;
        }
        return count;
    }

    private int stonesAround() {
        int count = 0;
        for (int x = -1; x <= 3; x++) for (int y = 63; y <= 67; y++) for (int z = -1; z <= 3; z++) {
            boolean inArea = x >= 0 && x <= 2 && y >= 64 && y <= 66 && z >= 0 && z <= 2;
            if (!inArea && world.getBlockAt(x, y, z).getType() == Material.STONE) count++;
        }
        return count;
    }

    private Entity spawn(double x, double y, double z, EntityType type) {
        return world.spawnEntity(new Location(world, x, y, z), type);
    }

    private List<EntityType> livingTypesInArea() {
        return world.getEntities().stream()
                .filter(e -> e.isValid() && e.getType() != EntityType.PLAYER)
                .filter(e -> e.getLocation().getX() >= 0 && e.getLocation().getX() < 3)
                .map(Entity::getType).sorted().toList();
    }

    private List<String> tabComplete(String... args) {
        PluginCommand command = plugin.getCommand("structra");
        assertNotNull(command);
        return command.tabComplete(player, "structra", args);
    }

    /** Lets more scheduled work run, in case a terminated task would still do something. */
    private void idle() {
        for (int i = 0; i < 50; i++) {
            server.getScheduler().performTicks(20);
            try {
                Thread.sleep(2);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    // --- blocks ---

    @Test
    void clearsTheSelectionToAirAndNothingAroundIt() {
        int around = stonesAround();

        clear("-b 1000");

        assertEquals(0, stonesInArea());
        assertEquals(around, stonesAround());
        assertTrue(said("Cleared '" + BLOCKS + " blocks and 0 entities' in world 'world'"), "messages: " + messages);
    }

    @Test
    void clearsOneBatchPerPeriodInTheDefaultOrder() {
        player.performCommand("structra clear -b 3 --skipHistory");

        runUntil(() -> stonesInArea() < BLOCKS);
        assertEquals(BLOCKS - 3, stonesInArea());
        for (int x = 0; x <= 2; x++) assertEquals(Material.AIR, world.getBlockAt(x, 64, 0).getType(), "x first");

        server.getScheduler().performTicks(19);
        assertEquals(BLOCKS - 3, stonesInArea(), "the next batch waits for the next period");

        runUntil(() -> stonesInArea() < BLOCKS - 3);
        assertEquals(BLOCKS - 6, stonesInArea());
        for (int x = 0; x <= 2; x++) assertEquals(Material.AIR, world.getBlockAt(x, 65, 0).getType(), "then y");

        runUntil(() -> RunningTasks.all().isEmpty());
        assertEquals(0, stonesInArea());
    }

    @Test
    void clearsContainersWithoutDroppingTheirItems() {
        world.getBlockAt(1, 65, 1).setType(Material.CHEST);

        clear("-b 1000 --skipHistory");

        assertEquals(Material.AIR, world.getBlockAt(1, 65, 1).getType());
        assertEquals(List.of(), world.getEntities().stream().filter(e -> e.getType() == EntityType.ITEM).toList());
    }

    // --- entities ---

    @Test
    void removesDecorationsAndOtherEntitiesInTheArea() {
        spawn(0.5, 64, 0.5, EntityType.ARMOR_STAND);
        spawn(1.5, 65, 1.5, EntityType.ZOMBIE);

        clear("-b 1000 --skipHistory");

        assertEquals(List.of(), livingTypesInArea());
        assertTrue(said("Cleared '" + BLOCKS + " blocks and 2 entities'"), "messages: " + messages);
    }

    @Test
    void removesEachEntityWithItsBlock() {
        Entity first = spawn(0.5, 64, 0.5, EntityType.ARMOR_STAND);
        Entity last = spawn(2.5, 66, 2.5, EntityType.ZOMBIE);

        player.performCommand("structra clear -b 1 --skipHistory");
        runUntil(() -> !first.isValid());
        assertTrue(last.isValid(), "the zombie's block (the last one) is not cleared yet");
        assertEquals(Material.STONE, world.getBlockAt(2, 66, 2).getType());

        runUntil(() -> RunningTasks.all().isEmpty());
        assertFalse(last.isValid());
    }

    @Test
    void skipDecorationsKeepsDecorations() {
        spawn(0.5, 64, 0.5, EntityType.ARMOR_STAND);
        spawn(1.5, 65, 1.5, EntityType.ZOMBIE);

        clear("-b 1000 --skipHistory --skipDecorations");

        assertEquals(List.of(EntityType.ARMOR_STAND), livingTypesInArea());
    }

    @Test
    void skipEntitiesKeepsOtherEntities() {
        spawn(0.5, 64, 0.5, EntityType.ARMOR_STAND);
        spawn(1.5, 65, 1.5, EntityType.ZOMBIE);

        clear("-b 1000 --skipHistory --skipEntities");

        assertEquals(List.of(EntityType.ZOMBIE), livingTypesInArea());
    }

    @Test
    void leavesPlayersAndEntitiesOutsideTheArea() {
        PlayerMock inside = server.addPlayer();
        inside.teleport(new Location(world, 1.5, 65, 1.5));
        Entity outside = spawn(3.5, 64, 0.5, EntityType.ZOMBIE);
        Entity below = spawn(0.5, 63, 0.5, EntityType.ARMOR_STAND);

        clear("-b 1000 --skipHistory");

        assertTrue(inside.isValid());
        assertTrue(outside.isValid());
        assertTrue(below.isValid());
    }

    // --- history ---

    @Test
    void savesAHistoryThatUndoesTheClear() {
        spawn(0.5, 64, 0.5, EntityType.ARMOR_STAND);
        spawn(1.5, 65, 1.5, EntityType.ZOMBIE);

        clear("-b 1000");
        assertEquals(0, stonesInArea());
        assertEquals(List.of(), livingTypesInArea());
        String history = onlyHistoryName();
        JsonNode root = read(historyFiles().get(0));
        assertTrue(root.path("SpawnedEntities").isArray(), "the clear's last history update was written");
        assertEquals(0, root.path("SpawnedEntities").size());

        undo(history);

        assertEquals(BLOCKS, stonesInArea());
        assertEquals(List.of(EntityType.ZOMBIE, EntityType.ARMOR_STAND).stream().sorted().toList(), livingTypesInArea());
    }

    @Test
    void skipHistorySavesNoHistory() {
        clear("-b 1000 --skipHistory");

        assertEquals(0, stonesInArea());
        assertEquals(List.of(), historyFiles());
    }

    // --- terminate ---

    @Test
    void terminatedWhileSavingHistoryClearsNothing() {
        player.performCommand("structra clear -b 1");
        RunningTask task = onlyTask();
        assertEquals(RunningTask.Kind.CLEAR, task.getKind());
        server.getScheduler().performTicks(41);
        assertEquals("saving history", task.getStage());

        player.performCommand("structra terminate " + task.getId());
        assertTrue(said("terminated while saving its history; nothing was cleared"), "messages: " + messages);

        idle();
        assertEquals(BLOCKS, stonesInArea());
        assertEquals(List.of(), historyFiles());
        assertTrue(RunningTasks.all().isEmpty());
    }

    @Test
    void terminatedWhileClearingKeepsWhatWasClearedAndCanBeUndone() {
        player.performCommand("structra clear -b 1");
        RunningTask task = onlyTask();
        runUntil(() -> task.getStage().equals("clearing") && task.getProgress() > 0);
        assertSame(task, onlyTask(), "the history stage and the clear are one task");

        player.performCommand("structra terminate " + task.getId());
        assertTrue(said("was terminated at"), "messages: " + messages);
        String history = onlyHistoryName();
        runUntil(() -> !HistoryLocks.isLocked(history));

        idle();
        int left = stonesInArea();
        assertTrue(left > 0 && left < BLOCKS, "stones left: " + left);

        undo(history);
        assertEquals(BLOCKS, stonesInArea());
    }

    // --- arguments ---

    @Test
    void refusesAMissingSelection() {
        Cache.removeSelections(player);

        player.performCommand("structra clear");

        assertTrue(said("You have missing positions."), "messages: " + messages);
        assertTrue(RunningTasks.all().isEmpty());
    }

    @Test
    void refusesPositionsInDifferentWorlds() {
        EntityTestWorld.add(server, "other");
        Cache.getSelections(player).setPosition2(new Position(0, 64, 0, "other"));

        player.performCommand("structra clear");

        assertTrue(said("Your positions are in different worlds ('world' and 'other')."), "messages: " + messages);
        assertEquals(BLOCKS, stonesInArea());
    }

    @Test
    void refusesPositionalArguments() {
        player.performCommand("structra clear 1 2 3 world");

        assertTrue(said("Usage: /structra clear [--batchSize <n>] [--skipHistory] [--skipDecorations] [--skipEntities]"), "messages: " + messages);
        assertTrue(RunningTasks.all().isEmpty());
    }

    @Test
    void refusesAnInvalidBatchSize() {
        player.performCommand("structra clear -b 0");

        assertTrue(said("Invalid batch size '0'."), "messages: " + messages);
        assertTrue(RunningTasks.all().isEmpty());
    }

    @Test
    void needsThePermission() {
        player.setOp(false);

        player.performCommand("structra clear");

        assertTrue(said("You do not have permission to use this command."), "messages: " + messages);
        assertTrue(RunningTasks.all().isEmpty());
    }

    @Test
    void suggestsItsFlags() {
        assertEquals(List.of("--batchSize", "--skipHistory", "--skipDecorations", "--skipEntities"), tabComplete("clear", "-"));
        assertEquals(List.of("--skipDecorations", "--skipEntities"), tabComplete("clear", "--skipHistory", "--s"));
        assertEquals(List.of("50", "100", "500", "1000"), tabComplete("clear", "-b", ""));
        assertEquals(List.of(), tabComplete("clear", ""));
    }

    private static JsonNode read(File file) {
        try {
            return JsonHelper.OBJECT_MAPPER.readTree(file);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
