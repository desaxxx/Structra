package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.Cache;
import com.desoi.structra.testutil.Ticks;
import com.desoi.structra.util.JsonHelper;
import com.desoi.structra.writer.StructureWriter;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.command.ConsoleCommandSenderMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code --batchSize <n>} ({@code -b}) for write, paste and pasteHistory: the same argument order for players and the
 * console, and the old positional batch size is refused with the usage.
 * <p>
 * The batch size is seen through the paste's duration: tasks run every 20 ticks, so a 64 block structure finishes in
 * the first run with the default (500) but needs three runs with a batch size of 32.
 */
class BatchSizeFlagTest {

    private static final int SIZE = 4; // 64 blocks: more than the old default (50), less than the new one
    private static final int FIRST_RUN = 20;

    private ServerMock server;
    private Structra plugin;
    private PlayerMock player;
    private ConsoleCommandSenderMock console;
    private World world;

    @BeforeEach
    void setUp() throws IOException {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(Structra.class);
        world = server.addSimpleWorld("world");
        player = server.addPlayer();
        player.setOp(true);
        player.teleport(new Location(world, 0, 64, 0));
        console = (ConsoleCommandSenderMock) server.getConsoleSender();
        writeFile(plugin.getSavesFolder(), "house", structure());
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    // --- helpers ---

    /** A SIZE^3 cube of gold blocks at relative (0, 0, 0). */
    private static ObjectNode structure() {
        ObjectNode root = JsonHelper.OBJECT_MAPPER.createObjectNode();
        root.put("Version", StructureWriter.WRITER_VERSION);
        ObjectNode size = root.putObject("Size");
        size.put("x", SIZE);
        size.put("y", SIZE);
        size.put("z", SIZE);
        size.put("Total", SIZE * SIZE * SIZE);
        ObjectNode relative = root.putObject("Relative");
        relative.put("x", 0);
        relative.put("y", 0);
        relative.put("z", 0);
        root.putObject("Palette").put(Material.GOLD_BLOCK.getKey().toString(), 0);
        ArrayNode blockData = root.putArray("BlockData");
        for (int i = 0; i < SIZE * SIZE * SIZE; i++) blockData.add(0);
        root.putObject("TileEntities");
        root.putObject("Entities");
        return root;
    }

    private static void writeFile(File folder, String name, ObjectNode root) throws IOException {
        JsonHelper.OBJECT_MAPPER.writeValue(new File(folder, name + Structra.FILE_EXTENSION), root);
    }

    private void writeHistory(String name, int x, int y, int z) throws IOException {
        ObjectNode root = structure();
        ObjectNode origin = root.putObject("Origin");
        origin.put("x", x);
        origin.put("y", y);
        origin.put("z", z);
        origin.put("world", "world");
        writeFile(plugin.getHistoryFolder(), name, root);
    }

    private static Supplier<String> messagesOf(CommandSender sender) {
        if (sender instanceof PlayerMock p) return p::nextMessage;
        return ((ConsoleCommandSenderMock) sender)::nextMessage;
    }

    /** Runs the command and ticks until its paste or write finished (file saved); returns the ticks it took. */
    private int ticksUntilDone(CommandSender sender, String command) {
        Supplier<String> next = messagesOf(sender);
        while (next.get() != null) ; // drop older messages
        server.dispatchCommand(sender, command);
        List<String> messages = new ArrayList<>();
        for (int ticks = 0; ticks < 2_000; ticks++) {
            String message;
            while ((message = next.get()) != null) messages.add(message);
            if (messages.stream().anyMatch(m -> m.contains("Pasted '") || m.contains("Saved '"))) return ticks;
            server.getScheduler().performOneTick();
            sleepForAsyncSave();
        }
        fail("did not finish: " + messages);
        return -1;
    }

    /** Gives the async file save time to finish between ticks, like {@link Ticks#runUntil}. */
    private static void sleepForAsyncSave() {
        try {
            Thread.sleep(2);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Runs the command and returns what the sender was told right away. */
    private List<String> run(CommandSender sender, String command) {
        Supplier<String> next = messagesOf(sender);
        while (next.get() != null) ;
        server.dispatchCommand(sender, command);
        server.getScheduler().performOneTick();
        List<String> messages = new ArrayList<>();
        String message;
        while ((message = next.get()) != null) messages.add(message);
        return messages;
    }

    private static boolean saidUsage(List<String> messages, String subCommand) {
        return messages.stream().anyMatch(m -> m.startsWith("Usage: /structra " + subCommand + " <fileName>"));
    }

    private Material blockAt(int x, int y, int z) {
        return world.getBlockAt(x, y, z).getType();
    }

    private List<String> tabComplete(String... args) {
        PluginCommand command = plugin.getCommand("structra");
        assertNotNull(command);
        return command.tabComplete(player, "structra", args);
    }

    // --- batch size ---

    @Test
    void defaultBatchSizeIs500() {
        assertEquals(500, CommandOptions.DEFAULT_BATCH_SIZE);
        assertTrue(ticksUntilDone(player, "structra paste house --skipHistory") < FIRST_RUN);
        assertEquals(Material.GOLD_BLOCK, blockAt(0, 64, 0));
        assertEquals(Material.GOLD_BLOCK, blockAt(SIZE - 1, 64 + SIZE - 1, SIZE - 1));
    }

    @Test
    void batchSizeFlagAliasAndEqualsFormAreUsed() {
        assertTrue(ticksUntilDone(player, "structra paste house --batchSize 32 --skipHistory") >= 2 * FIRST_RUN);
        assertTrue(ticksUntilDone(player, "structra paste house -b 32 --skipHistory") >= 2 * FIRST_RUN);
        assertTrue(ticksUntilDone(player, "structra paste house --batchsize=32 --skipHistory") >= 2 * FIRST_RUN);
    }

    @Test
    void batchSizeFlagCanComeBeforeTheFileName() {
        assertTrue(ticksUntilDone(player, "structra paste -b 32 house --skipHistory") >= 2 * FIRST_RUN);
        assertEquals(Material.GOLD_BLOCK, blockAt(0, 64, 0));
    }

    @Test
    void invalidBatchSizesAreRefused() {
        for (String value : List.of("0", "-3", "abc", "1.5")) {
            List<String> messages = run(player, "structra paste house -b " + value + " --skipHistory");
            assertTrue(messages.stream().anyMatch(m -> m.contains("Invalid batch size '" + value + "'")), value + ": " + messages);
        }
        assertEquals(Material.AIR, blockAt(0, 64, 0));
    }

    @Test
    void missingBatchSizeIsReportedWithItsSpelling() {
        assertEquals(List.of("Missing value for --batchSize"), run(player, "structra paste house -b"));
        assertEquals(List.of("Missing value for --batchSize"), run(player, "structra pasteHistory h --batchSize"));
    }

    // --- old positional batch size ---

    @Test
    void oldPlayerFormsShowTheUsage() throws IOException {
        writeHistory("h", 50, 64, 50);
        assertTrue(saidUsage(run(player, "structra paste house 1000"), "paste"));
        assertTrue(saidUsage(run(player, "structra paste house 1000 10 64 10 world"), "paste"));
        assertTrue(saidUsage(run(player, "structra pasteHistory h 1000"), "pasteHistory"));

        Cache.getSelections(player).setPosition1(new Position(0, 64, 0, "world"));
        Cache.getSelections(player).setPosition2(new Position(1, 65, 1, "world"));
        assertTrue(saidUsage(run(player, "structra write saved 1000"), "write"));

        for (int i = 0; i < 3 * FIRST_RUN; i++) server.getScheduler().performOneTick();
        assertEquals(Material.AIR, blockAt(0, 64, 0));
        assertEquals(Material.AIR, blockAt(10, 64, 10));
        assertEquals(Material.AIR, blockAt(50, 64, 50));
        assertFalse(new File(plugin.getSavesFolder(), "saved" + Structra.FILE_EXTENSION).exists());
    }

    @Test
    void oldConsoleFormShowsTheUsage() {
        assertTrue(saidUsage(run(console, "structra paste house 20 64 20 world 1000"), "paste"));
        for (int i = 0; i < 3 * FIRST_RUN; i++) server.getScheduler().performOneTick();
        assertEquals(Material.AIR, blockAt(20, 64, 20));
    }

    // --- same order for players and the console ---

    @Test
    void consoleUsesTheSameOrderAsPlayers() {
        assertTrue(ticksUntilDone(console, "structra paste house 20 64 20 world -b 32 --skipHistory") >= 2 * FIRST_RUN);
        assertEquals(Material.GOLD_BLOCK, blockAt(20, 64, 20));

        assertTrue(ticksUntilDone(player, "structra paste house 30 64 30 world --batchSize 32 --skipHistory") >= 2 * FIRST_RUN);
        assertEquals(Material.GOLD_BLOCK, blockAt(30, 64, 30));
    }

    @Test
    void consoleWithoutOriginIsTold() {
        List<String> messages = run(console, "structra paste house -b 32");
        assertTrue(messages.stream().anyMatch(m -> m.contains("has to give the origin")), "messages: " + messages);
        assertTrue(saidUsage(messages, "paste"), "messages: " + messages);
    }

    @Test
    void invalidCoordinatesAreRefused() {
        List<String> messages = run(player, "structra paste house a 64 0 world");
        assertTrue(messages.stream().anyMatch(m -> m.contains("Invalid coordinates 'a 64 0'")), "messages: " + messages);
        assertEquals(Material.AIR, blockAt(0, 64, 0));
    }

    @Test
    void writeUsesTheBatchSizeFlag() {
        Cache.getSelections(player).setPosition1(new Position(0, 64, 0, "world"));
        Cache.getSelections(player).setPosition2(new Position(SIZE - 1, 64 + SIZE - 1, SIZE - 1, "world"));

        Cache.getSelections(console).setPosition1(new Position(0, 64, 0, "world"));
        Cache.getSelections(console).setPosition2(new Position(SIZE - 1, 64 + SIZE - 1, SIZE - 1, "world"));

        int fast = ticksUntilDone(player, "structra write fast");
        int slow = ticksUntilDone(console, "structra write slow 0 64 0 world -b 32");
        assertTrue(fast < FIRST_RUN, "fast: " + fast);
        assertTrue(slow >= 2 * FIRST_RUN, "slow: " + slow);
        Ticks.runUntil(server, () -> new File(plugin.getSavesFolder(), "slow" + Structra.FILE_EXTENSION).exists());
    }

    @Test
    void pasteHistoryUsesTheBatchSizeFlag() throws IOException {
        writeHistory("fast", 50, 64, 50);
        writeHistory("slow", 60, 64, 60);

        assertTrue(ticksUntilDone(player, "structra pasteHistory fast") < FIRST_RUN);
        assertTrue(ticksUntilDone(console, "structra pasteHistory slow -b 32") >= 2 * FIRST_RUN);
        assertEquals(Material.GOLD_BLOCK, blockAt(60, 64, 60));
    }

    // --- tab completion ---

    @Test
    void batchSizeValuesAreSuggested() {
        List<String> values = List.of("50", "100", "500", "1000");
        assertEquals(values, tabComplete("paste", "house", "--batchSize", ""));
        assertEquals(values, tabComplete("write", "house", "-b", ""));
        assertEquals(values, tabComplete("pasteHistory", "h", "-b", ""));
        assertEquals(List.of("50", "500"), tabComplete("paste", "house", "-b", "5"));
    }

    @Test
    void pasteHistorySuggestsOnlyTheBatchSizeFlag() {
        assertEquals(List.of("--batchSize"), tabComplete("pasteHistory", "h", "-"));
        assertEquals(List.of(), tabComplete("pasteHistory", "h", "-b", "100", "-"));
        assertEquals(List.of(), tabComplete("pasteHistory", "h", ""));
    }

    @Test
    void consoleGetsTheSamePositionalSuggestionsAsPlayers() {
        PluginCommand command = plugin.getCommand("structra");
        assertNotNull(command);
        assertEquals(List.of("<x>"), command.tabComplete(console, "structra", new String[]{"paste", "house", ""}));
        assertEquals(List.of("<x>"), tabComplete("paste", "house", ""));
        assertEquals(List.of("<world>"), command.tabComplete(console, "structra", new String[]{"write", "house", "1", "2", "3", ""}));
    }
}
