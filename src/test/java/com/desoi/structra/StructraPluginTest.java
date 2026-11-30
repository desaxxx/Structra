package com.desoi.structra;

import com.desoi.structra.command.MainCommand;
import org.bukkit.command.PluginCommand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.*;

class StructraPluginTest {

    private Structra plugin;

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
        plugin = MockBukkit.load(Structra.class);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void pluginEnables() {
        assertTrue(plugin.isEnabled());
        assertSame(plugin, Structra.getInstance());
    }

    @Test
    void createsDataFolders() {
        assertTrue(plugin.getSavesFolder().isDirectory());
        assertTrue(plugin.getHistoryFolder().isDirectory());
    }

    @Test
    void structraCommandIsHandledByMainCommand() {
        PluginCommand command = plugin.getCommand("structra");
        assertNotNull(command);
        assertInstanceOf(MainCommand.class, command.getExecutor());
        assertInstanceOf(MainCommand.class, command.getTabCompleter());
    }
}
