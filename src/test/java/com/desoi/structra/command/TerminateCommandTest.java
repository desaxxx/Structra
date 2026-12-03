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
import java.util.Set;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/** End-to-end checks of /structra terminate on writes, pastes (with and without history) and undos. */
class TerminateCommandTest {

    private static final int BLOCKS = 27; // 3x3x3 sample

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
        select(player);
        for (int x = 0; x <= 2; x++) for (int y = 64; y <= 66; y++) for (int z = 0; z <= 2; z++) {
            world.getBlockAt(x, y, z).setType(Material.STONE);
        }
        player.performCommand("structra write sample -b 1000");
        runUntil(() -> saveFile("sample").exists() && RunningTasks.all().isEmpty());
        player.teleport(new Location(world, 100, 64, 100));
        drain(player);
        messages.clear();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    // --- helpers ---

    private void select(PlayerMock target) {
        target.teleport(new Location(world, 0, 64, 0));
        Cache.getSelections(target).setPosition1(new Position(0, 64, 0, "world"));
        Cache.getSelections(target).setPosition2(new Position(2, 66, 2, "world"));
    }

    private void runUntil(BooleanSupplier done) {
        Ticks.runUntil(server, done);
    }

    private List<String> drain(PlayerMock target) {
        List<String> received = new ArrayList<>();
        String message;
        while ((message = target.nextMessage()) != null) received.add(message);
        if (target == player) messages.addAll(received);
        return received;
    }

    private boolean said(String text) {
        drain(player);
        return messages.stream().map(ChatColor::stripColor).anyMatch(m -> m != null && m.contains(text));
    }

    private File saveFile(String name) {
        return new File(plugin.getSavesFolder(), name + Structra.FILE_EXTENSION);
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

    @SuppressWarnings("unchecked")
    private static Set<String> locks() {
        try {
            Field field = HistoryLocks.class.getDeclaredField("LOCKED");
            field.setAccessible(true);
            return (Set<String>) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private RunningTask onlyTask() {
        List<RunningTask> tasks = RunningTasks.all();
        assertEquals(1, tasks.size(), "running tasks");
        return tasks.get(0);
    }

    private int stonesAtPaste() {
        int count = 0;
        for (int x = 100; x <= 102; x++) for (int y = 64; y <= 66; y++) for (int z = 100; z <= 102; z++) {
            if (world.getBlockAt(x, y, z).getType() == Material.STONE) count++;
        }
        return count;
    }

    /** Lets more scheduled work run, in case a terminated task would still do something. */
    private void idle() {
        for (int i = 0; i < 50; i++) {
            server.getScheduler().performTicks(20);
            try {
                Thread.sleep(2);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private List<String> tabComplete(String... args) {
        PluginCommand command = plugin.getCommand("structra");
        assertNotNull(command);
        return command.tabComplete(player, "structra", args);
    }

    // --- listing ---

    @Test
    void listWithoutTasksSaysSo() {
        player.performCommand("structra terminate");
        assertTrue(said("No running tasks."));
    }

    @Test
    void listShowsTheRunningTaskWithItsId() {
        player.performCommand("structra write other -b 1");
        RunningTask task = onlyTask();
        assertEquals(RunningTask.Kind.WRITE, task.getKind());

        player.performCommand("structra terminate");
        assertTrue(said("#" + task.getId() + " write 'other" + Structra.FILE_EXTENSION + "' - writing 0.0% (by " + player.getName() + ")"), "messages: " + messages);
    }

    @Test
    void finishedTasksLeaveTheList() {
        player.performCommand("structra paste sample -b 1000");
        runUntil(() -> said("Pasted '") && RunningTasks.all().isEmpty());
        String history = onlyHistoryName();
        runUntil(() -> !HistoryLocks.isLocked(history));

        player.performCommand("structra pasteHistory " + history + " -b 1000");
        assertEquals(RunningTask.Kind.UNDO, onlyTask().getKind());
        runUntil(() -> RunningTasks.all().isEmpty());
    }

    // --- write ---

    @Test
    void terminatedWriteSavesNoFile() {
        player.performCommand("structra write other -b 1");
        RunningTask task = onlyTask();
        server.getScheduler().performTicks(41);
        assertTrue(task.getProgress() > 0 && task.getProgress() < 1);

        player.performCommand("structra terminate " + task.getId());
        assertTrue(said("Terminated task #" + task.getId()));
        assertTrue(said("was terminated at"), "the owner is told: " + messages);
        assertTrue(RunningTasks.all().isEmpty());

        idle();
        assertFalse(saveFile("other").exists());
    }

    @Test
    void terminatedWriteCanBeStartedAgain() {
        player.performCommand("structra write other -b 1");
        player.performCommand("structra terminate " + onlyTask().getId());

        player.performCommand("structra write other -b 1000");
        runUntil(() -> saveFile("other").exists() && RunningTasks.all().isEmpty());
    }

    // --- paste ---

    @Test
    void pasteTerminatedWhileSavingHistoryPastesNothing() {
        player.performCommand("structra paste sample -b 1");
        RunningTask task = onlyTask();
        assertEquals(RunningTask.Kind.PASTE, task.getKind());
        server.getScheduler().performTicks(41);
        assertEquals("saving history", task.getStage());

        player.performCommand("structra terminate " + task.getId());
        assertTrue(said("terminated while saving its history"), "messages: " + messages);
        assertTrue(locks().isEmpty(), "history lock released");

        idle();
        assertEquals(List.of(), historyFiles());
        assertEquals(0, stonesAtPaste());
        assertTrue(RunningTasks.all().isEmpty());
    }

    @Test
    void pasteTerminatedWhilePastingKeepsWhatWasPlacedAndCanBeUndone() {
        player.performCommand("structra paste sample -b 1");
        RunningTask task = onlyTask();
        runUntil(() -> task.getStage().equals("pasting") && task.getProgress() > 0);
        assertSame(task, onlyTask(), "the history stage and the paste are one task");

        player.performCommand("structra terminate " + task.getId());
        assertTrue(said("was terminated at"), "messages: " + messages);
        runUntil(() -> locks().isEmpty());
        String history = onlyHistoryName();

        idle();
        int placed = stonesAtPaste();
        assertTrue(placed > 0 && placed < BLOCKS, "placed " + placed);
        assertTrue(read(historyFiles().get(0)).has("SpawnedEntities"), "the history file got its last update");

        player.performCommand("structra pasteHistory " + history + " -b 1000");
        runUntil(() -> RunningTasks.all().isEmpty());
        assertEquals(0, stonesAtPaste());
    }

    @Test
    void pasteWithoutHistoryCanBeTerminated() {
        player.performCommand("structra paste sample -b 1 --skipHistory");
        RunningTask task = onlyTask();
        runUntil(() -> task.getProgress() > 0);

        player.performCommand("structra terminate " + task.getId());
        idle();
        int placed = stonesAtPaste();
        assertTrue(placed > 0 && placed < BLOCKS, "placed " + placed);
        assertEquals(List.of(), historyFiles());
    }

    // --- undo ---

    @Test
    void terminatedUndoReleasesTheHistoryAndCanRunAgain() {
        player.performCommand("structra paste sample -b 1000");
        runUntil(() -> said("Pasted '") && RunningTasks.all().isEmpty() && locks().isEmpty());
        String history = onlyHistoryName();

        player.performCommand("structra pasteHistory " + history + " -b 1");
        RunningTask task = onlyTask();
        runUntil(() -> task.getProgress() > 0);
        assertEquals("undoing", task.getStage());

        player.performCommand("structra terminate " + task.getId());
        runUntil(() -> locks().isEmpty());
        idle();
        int left = stonesAtPaste();
        assertTrue(left > 0 && left < BLOCKS, "left " + left);

        player.performCommand("structra pasteHistory " + history + " -b 1000");
        runUntil(() -> RunningTasks.all().isEmpty());
        assertEquals(0, stonesAtPaste());
    }

    // --- ids and permissions ---

    @Test
    void unknownIdIsReported() {
        player.performCommand("structra terminate 42");
        assertTrue(said("No running task '42'"));
        player.performCommand("structra terminate abc");
        assertTrue(said("No running task 'abc'"));
    }

    @Test
    void hashPrefixedIdIsAccepted() {
        player.performCommand("structra write other -b 1");
        RunningTask task = onlyTask();
        player.performCommand("structra terminate #" + task.getId());
        assertTrue(RunningTasks.all().isEmpty());
    }

    @Test
    void othersTasksNeedTheOthersPermission() {
        PlayerMock other = server.addPlayer();
        other.addAttachment(plugin, "structra.terminate", true);
        player.performCommand("structra write other -b 1");
        RunningTask task = onlyTask();

        other.performCommand("structra terminate");
        assertTrue(drain(other).stream().anyMatch(m -> m.contains("No running tasks.")));
        other.performCommand("structra terminate " + task.getId());
        assertTrue(drain(other).stream().anyMatch(m -> m.contains("you can't terminate it")));
        assertSame(task, onlyTask());

        other.addAttachment(plugin, TerminateCommand.OTHERS_PERMISSION, true);
        other.performCommand("structra terminate " + task.getId());
        assertTrue(RunningTasks.all().isEmpty());
    }

    @Test
    void terminateAllStopsOnlyOwnTasksWithoutTheOthersPermission() {
        PlayerMock other = server.addPlayer();
        other.addAttachment(plugin, "structra.terminate", true);
        other.addAttachment(plugin, "structra.write", true);
        select(other);
        player.performCommand("structra write mine -b 1");
        other.performCommand("structra write theirs -b 1");
        assertEquals(2, RunningTasks.all().size());

        other.performCommand("structra terminate all");
        assertTrue(drain(other).stream().anyMatch(m -> m.contains("Terminated 1 task(s).")));
        assertTrue(onlyTask().isOwnedBy(player));

        player.performCommand("structra terminate all");
        assertTrue(RunningTasks.all().isEmpty());
    }

    @Test
    void tabCompletionSuggestsAllAndVisibleIds() {
        player.performCommand("structra write other -b 1");
        String id = String.valueOf(onlyTask().getId());
        assertEquals(List.of("all", id), tabComplete("terminate", ""));
        assertEquals(List.of("all"), tabComplete("terminate", "a"));
    }

    private static JsonNode read(File file) {
        try {
            return JsonHelper.OBJECT_MAPPER.readTree(file);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
