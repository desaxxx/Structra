package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.Cache;
import org.bukkit.command.PluginCommand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MainCommandTest {

    private ServerMock server;
    private Structra plugin;
    private PlayerMock player;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(Structra.class);
        player = server.addPlayer();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private List<String> tabComplete(String... args) {
        PluginCommand command = plugin.getCommand("structra");
        assertNotNull(command);
        return command.tabComplete(player, "structra", args);
    }

    @Test
    void noArgumentsIsInvalid() {
        player.setOp(true);
        player.performCommand("structra");
        player.assertSaid("Invalid command.");
    }

    @Test
    void unknownSubCommandIsInvalid() {
        player.setOp(true);
        player.performCommand("structra nope");
        player.assertSaid("Invalid command.");
    }

    @Test
    void subCommandWithoutPermissionIsRefused() {
        player.performCommand("structra delete something");
        player.assertSaid("You do not have permission to use this command.");
    }

    @Test
    void playerOnlySubCommandRefusesConsole() {
        server.getConsoleSender();
        assertTrue(server.dispatchCommand(server.getConsoleSender(), "structra tool"));
        assertEquals("Only players can use this command.", server.getConsoleSender().nextMessage());
    }

    @Test
    void missingFileNameShowsUsageInsteadOfFailing() {
        player.setOp(true);
        player.performCommand("structra delete");
        player.assertSaid("Usage: /structra delete <fileName>");
    }

    @Test
    void camelCaseSubCommandIsFound() {
        // pasteHistory used to be stored with its capital H and was never matched.
        player.setOp(true);
        player.performCommand("structra pasteHistory");
        player.assertSaid("Usage: /structra pasteHistory <fileName> [--batchSize <n>]");
    }

    @Test
    void subCommandNameIsCaseInsensitive() {
        player.setOp(true);
        player.performCommand("structra DELETE");
        player.assertSaid("Usage: /structra delete <fileName>");
    }

    @Test
    void deleteRemovesSavedStructure() throws IOException {
        player.setOp(true);
        File file = new File(plugin.getSavesFolder(), "house" + Structra.FILE_EXTENSION);
        assertTrue(file.createNewFile());

        player.performCommand("structra delete house");

        assertFalse(file.exists());
    }

    @Test
    void toolGivesSelectorTool() {
        player.setOp(true);
        player.performCommand("structra tool");
        assertTrue(player.getInventory().containsAtLeast(Structra.SELECTOR_TOOL, 1));
    }

    @Test
    void tabCompletesSubCommandsForOp() {
        player.setOp(true);
        List<String> suggestions = tabComplete("p");
        assertEquals(List.of("pastehistory", "paste", "pos1", "pos2").stream().sorted().toList(), suggestions);
    }

    @Test
    void tabCompleteHidesSubCommandsWithoutPermission() {
        assertTrue(tabComplete("").isEmpty());
    }

    @Test
    void tabCompleteDelegatesToSubCommand() {
        player.setOp(true);
        assertEquals(List.of("<x>"), tabComplete("pos1", ""));
    }

    @Test
    void flagsDoNotCountAsRequiredArguments() {
        player.setOp(true);
        player.performCommand("structra delete --skipHistory");
        player.assertSaid("Usage: /structra delete <fileName>");
    }

    @Test
    void valuedFlagWithoutValueIsReported() {
        player.setOp(true);
        player.performCommand("structra paste house --rotate");
        player.assertSaid("Missing value for --rotate");
    }

    @Test
    void aliasWithoutValueIsReportedWithCanonicalName() {
        player.setOp(true);
        player.performCommand("structra paste house -r --skipHistory");
        player.assertSaid("Missing value for --rotate");
    }

    @Test
    void invalidRotationIsRejected() throws IOException {
        player.setOp(true);
        assertTrue(new File(plugin.getSavesFolder(), "house" + Structra.FILE_EXTENSION).createNewFile());

        player.performCommand("structra paste house --rotate 45");

        String message = player.nextMessage();
        assertNotNull(message);
        assertTrue(message.contains("Invalid rotation '45'"), message);
    }

    @Test
    void negativeCoordinatesAreNotFlags() {
        player.setOp(true);
        String world = player.getWorld().getName();

        player.performCommand("structra pos1 -5 64 -120 " + world);

        Position position = Cache.getSelections(player).getPosition1();
        assertNotNull(position);
        assertEquals(-5, position.getX());
        assertEquals(64, position.getY());
        assertEquals(-120, position.getZ());
    }

    // --- flag suggestions ---

    @Test
    void pasteSuggestsAllFlagsForADash() {
        player.setOp(true);
        assertEquals(List.of("--batchSize", "--rotate", "--skipHistory", "--skipDecorations", "--skipEntities"), tabComplete("paste", "house", "-"));
    }

    @Test
    void flagSuggestionsAreFilteredByPrefixAnywhereInTheCommand() {
        player.setOp(true);
        assertEquals(List.of("--skipHistory", "--skipDecorations", "--skipEntities"), tabComplete("paste", "house", "--s"));
        assertEquals(List.of("--skipEntities"), tabComplete("paste", "house", "1", "2", "3", "world", "--skipe"));
    }

    @Test
    void flagsAlreadyGivenAreNotSuggestedAgain() {
        player.setOp(true);
        assertEquals(List.of("--skipDecorations", "--skipEntities"), tabComplete("paste", "house", "--skipHistory", "--s"));
    }

    @Test
    void rotationValuesAreSuggestedAfterTheRotateFlagOrItsAlias() {
        player.setOp(true);
        assertEquals(List.of("90", "180", "270", "LEFT", "RIGHT", "BACK"), tabComplete("paste", "house", "--rotate", ""));
        assertEquals(List.of("180"), tabComplete("paste", "house", "-r", "1"));
    }

    @Test
    void positionalSuggestionsSkipFlags() {
        player.setOp(true);
        assertEquals(List.of("<x>"), tabComplete("paste", "house", "--rotate", "90", "--skipHistory", ""));
        assertEquals(List.of("<y>"), tabComplete("write", "house", "--skipEntities", "100", ""));
        assertEquals(List.of("<z>"), tabComplete("paste", "house", "-b", "100", "1", "2", ""));
    }

    @Test
    void negativeCoordinatesAreNotTakenForFlags() {
        player.setOp(true);
        assertEquals(List.of("<x>"), tabComplete("paste", "house", "-5"));
        assertEquals(List.of("<y>"), tabComplete("paste", "house", "100", "-5"));
    }

    @Test
    void pasteSuggestsSavedFileNames() throws IOException {
        player.setOp(true);
        assertTrue(new File(plugin.getSavesFolder(), "house" + Structra.FILE_EXTENSION).createNewFile());
        assertTrue(new File(plugin.getSavesFolder(), "hut" + Structra.FILE_EXTENSION).createNewFile());
        assertTrue(new File(plugin.getSavesFolder(), "tower" + Structra.FILE_EXTENSION).createNewFile());

        assertEquals(List.of("house", "hut", "tower"), tabComplete("paste", "").stream().sorted().toList());
        assertEquals(List.of("house", "hut"), tabComplete("paste", "h").stream().sorted().toList());
        assertEquals(List.of("tower"), tabComplete("paste", "--rotate", "90", "-b", "100", "t"));
        assertEquals(List.of("<x>"), tabComplete("paste", "house", ""));
    }

    @Test
    void pasteHistorySuggestsTheNewestHistoryFirst() throws IOException {
        player.setOp(true);
        List<String> names = List.of(
                "history_2026-12-10_09-30-00-500",
                "history_2025-01-02_10-00-00",       // written before 2.0-beta4, without milliseconds
                "history_2026-12-10_09-30-00-050",
                "history_2026-12-10_11-05-12-000",
                "history_2026-11-30_23-59-59-999");
        for (String name : names) {
            assertTrue(new File(plugin.getHistoryFolder(), name + Structra.FILE_EXTENSION).createNewFile());
        }

        assertEquals(List.of(
                "history_2026-12-10_11-05-12-000",
                "history_2026-12-10_09-30-00-500",
                "history_2026-12-10_09-30-00-050",
                "history_2026-11-30_23-59-59-999",
                "history_2025-01-02_10-00-00"), tabComplete("pasteHistory", ""));
    }

    @Test
    void writeSuggestsAPlaceholderForTheNewFileName() throws IOException {
        player.setOp(true);
        assertTrue(new File(plugin.getSavesFolder(), "house" + Structra.FILE_EXTENSION).createNewFile());

        assertEquals(List.of("<fileName>"), tabComplete("write", ""));
    }

    @Test
    void writeSuggestsItsEntityFlags() {
        player.setOp(true);
        assertEquals(List.of("--batchSize", "--skipDecorations", "--skipEntities"), tabComplete("write", "house", "-"));
    }

    @Test
    void usageListsTheFlags() {
        player.setOp(true);
        player.performCommand("structra paste");
        player.assertSaid("Usage: /structra paste <fileName> [x y z world] [--batchSize <n>] [--rotate <90|180|270>] [--skipHistory] [--skipDecorations] [--skipEntities]");
        player.performCommand("structra write");
        player.assertSaid("Usage: /structra write <fileName> [x y z world] [--batchSize <n>] [--skipDecorations] [--skipEntities]");
    }
}
