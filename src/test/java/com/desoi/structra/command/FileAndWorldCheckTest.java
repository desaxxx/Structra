package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.Cache;
import com.desoi.structra.testutil.EntityTestWorld;
import com.desoi.structra.testutil.Ticks;
import com.desoi.structra.util.Util;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** File names that would leave the saves/history folder, and writes whose selection is in another world. */
class FileAndWorldCheckTest {

    private ServerMock server;
    private Structra plugin;
    private PlayerMock player;
    private World world;
    private World other;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(Structra.class);
        world = EntityTestWorld.add(server, "world");
        other = EntityTestWorld.add(server, "other");
        player = server.addPlayer();
        player.setOp(true);
        player.teleport(new Location(world, 0, 64, 0));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private List<String> messages() {
        List<String> messages = new ArrayList<>();
        String message;
        while ((message = player.nextMessage()) != null) messages.add(message);
        return messages;
    }

    private void assertSaid(String part) {
        List<String> messages = messages();
        assertTrue(messages.stream().anyMatch(m -> m.contains(part)), "messages: " + messages);
    }

    private void select(String world1, String world2) {
        Cache.getSelections(player).setPosition1(new Position(0, 64, 0, world1));
        Cache.getSelections(player).setPosition2(new Position(1, 65, 1, world2));
    }

    // --- file names ---

    @ParameterizedTest
    @ValueSource(strings = {"../escaped", "..\\escaped", "sub/escaped", "../history/escaped"})
    void structraFileRejectsNamesLeavingTheFolder(String name) {
        assertNull(Util.structraFile(plugin.getSavesFolder(), name));
    }

    @Test
    void structraFileAcceptsPlainNames() {
        assertEquals(new File(plugin.getSavesFolder(), "my..house" + Structra.FILE_EXTENSION), Util.structraFile(plugin.getSavesFolder(), "my..house"));
        assertNull(Util.structraFile(plugin.getSavesFolder(), ""));
    }

    @Test
    void deleteCannotReachTheHistoryFolder() throws IOException {
        File history = new File(plugin.getHistoryFolder(), "history_x" + Structra.FILE_EXTENSION);
        Files.writeString(history.toPath(), "{}");

        player.performCommand("structra delete ../history/history_x");

        assertSaid("Invalid file name");
        assertTrue(history.exists());
    }

    @Test
    void writeCannotLeaveTheSavesFolder() {
        select("world", "world");

        player.performCommand("structra write ../escaped -b 1000");

        assertSaid("Invalid file name");
        assertFalse(new File(plugin.getDataFolder(), "escaped" + Structra.FILE_EXTENSION).exists());
    }

    @Test
    void pasteAndPasteHistoryRejectEscapingNames() {
        player.performCommand("structra paste ../history/history_x");
        assertSaid("Invalid file name");
        player.performCommand("structra pasteHistory ../saves/sample");
        assertSaid("Invalid file name");
    }

    // --- selection world ---

    @Test
    void writeRefusesPositionsInDifferentWorlds() {
        select("world", "other");

        player.performCommand("structra write split -b 1000");

        assertSaid("different worlds");
        assertFalse(new File(plugin.getSavesFolder(), "split" + Structra.FILE_EXTENSION).exists());
    }

    @Test
    void writeRefusesASelectionInAnotherWorldThanTheOrigin() {
        select("other", "other");

        player.performCommand("structra write elsewhere -b 1000");

        assertSaid("selection is in world 'other'");
        assertFalse(new File(plugin.getSavesFolder(), "elsewhere" + Structra.FILE_EXTENSION).exists());
    }

    @Test
    void writeWorksWhenSelectionAndOriginShareAWorld() {
        player.teleport(new Location(other, 0, 64, 0));
        select("other", "other");

        player.performCommand("structra write same -b 1000");

        File file = new File(plugin.getSavesFolder(), "same" + Structra.FILE_EXTENSION);
        Ticks.runUntil(server, file::exists);
    }
}
