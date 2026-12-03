package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.Cache;
import com.desoi.structra.testutil.EntityTestWorld;
import org.bukkit.Location;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Commands report invalid input and failures to the sender instead of throwing or staying silent. */
class CommandErrorsTest {

    private Structra plugin;
    private PlayerMock player;

    @BeforeEach
    void setUp() {
        ServerMock server = MockBukkit.mock();
        plugin = MockBukkit.load(Structra.class);
        EntityTestWorld world = EntityTestWorld.add(server, "world");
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

    @Test
    void writeWithANonPositiveBatchSizeTellsTheSender() {
        Cache.getSelections(player).setPosition1(new Position(0, 64, 0, "world"));
        Cache.getSelections(player).setPosition2(new Position(1, 65, 1, "world"));

        assertDoesNotThrow(() -> player.performCommand("structra write zero 0"));

        List<String> messages = messages();
        assertTrue(messages.stream().anyMatch(m -> m.contains("Batch size must be positive")), "messages: " + messages);
        assertFalse(new File(plugin.getSavesFolder(), "zero" + Structra.FILE_EXTENSION).exists());
    }

    @Test
    void deleteThatFailsTellsTheSender() throws IOException {
        // a non-empty directory with the save's name: it exists but cannot be deleted
        File stuck = new File(plugin.getSavesFolder(), "stuck" + Structra.FILE_EXTENSION);
        assertTrue(stuck.mkdirs());
        Files.writeString(new File(stuck, "inner").toPath(), "x");

        player.performCommand("structra delete stuck");

        List<String> messages = messages();
        assertTrue(messages.stream().anyMatch(m -> m.contains("Couldn't delete file 'stuck'")), "messages: " + messages);
        assertTrue(stuck.exists());
    }
}
