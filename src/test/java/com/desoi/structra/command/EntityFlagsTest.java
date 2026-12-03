package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.Cache;
import com.desoi.structra.testutil.EntityTestWorld;
import com.desoi.structra.testutil.Ticks;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.bukkit.Location;
import org.bukkit.World;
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

import static org.junit.jupiter.api.Assertions.*;

/** End-to-end checks of --skipDecorations / --skipEntities on write and paste. */
class EntityFlagsTest {

    private ServerMock server;
    private Structra plugin;
    private PlayerMock player;
    private World world;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(Structra.class);
        world = EntityTestWorld.add(server, "world");
        player = server.addPlayer();
        player.setOp(true);
        player.teleport(new Location(world, 0, 64, 0));
        Cache.getSelections(player).setPosition1(new Position(0, 64, 0, "world"));
        Cache.getSelections(player).setPosition2(new Position(2, 66, 2, "world"));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private void spawnSamples() {
        world.spawnEntity(new Location(world, 1.5, 64, 1.5), EntityType.ARMOR_STAND); // decorative
        world.spawnEntity(new Location(world, 1.5, 65, 1.5), EntityType.ZOMBIE);      // other
    }

    private File saveFile(String name) {
        return new File(plugin.getSavesFolder(), name + Structra.FILE_EXTENSION);
    }

    private void runUntil(java.util.function.BooleanSupplier done) {
        Ticks.runUntil(server, done);
    }

    private List<String> write(String name, String... flags) throws IOException {
        player.performCommand(("structra write " + name + " -b 1000 " + String.join(" ", flags)).trim());
        File file = saveFile(name);
        runUntil(file::exists);
        server.getScheduler().performTicks(5);
        return savedTypes(file);
    }

    private static List<String> savedTypes(File file) throws IOException {
        JsonNode root = new ObjectMapper().readTree(file);
        List<String> types = new ArrayList<>();
        root.path("Entities").forEach(list -> list.forEach(e -> types.add(e.path("Type").asText())));
        types.sort(null);
        return types;
    }

    private List<String> paste(String name, String... flags) {
        removeNonPlayers();
        player.teleport(new Location(world, 100, 64, 100));
        player.performCommand(("structra paste " + name + " -b 1000 --skipHistory " + String.join(" ", flags)).trim());
        messages.clear();
        runUntil(this::pasteFinished);
        List<String> types = new ArrayList<>();
        for (Entity e : world.getEntities()) {
            // only count what the paste created around x/z = 100, not the originals at 0
            if (e.isValid() && e.getType() != EntityType.PLAYER && e.getLocation().getX() >= 50) {
                types.add(e.getType().name());
            }
        }
        types.sort(null);
        return types;
    }

    private void removeNonPlayers() {
        for (Entity e : new ArrayList<>(world.getEntities())) {
            if (e.getType() != EntityType.PLAYER) e.remove();
        }
    }

    private final List<String> messages = new ArrayList<>();

    /** Reads (and keeps) the player's messages; true once the paste finish message arrived. */
    private boolean pasteFinished() {
        String message;
        while ((message = player.nextMessage()) != null) messages.add(message);
        return messages.stream().anyMatch(m -> m.contains("Pasted '"));
    }

    /** Writes a structure holding one decorative and one other entity, then clears the world. */
    private String writeSample() throws IOException {
        spawnSamples();
        assertEquals(List.of("ARMOR_STAND", "ZOMBIE"), write("sample"));
        while (player.nextMessage() != null) { /* drain */ }
        return "sample";
    }

    // --- write ---

    @Test
    void writeWithoutFlagsSavesAllEntities() throws IOException {
        spawnSamples();
        assertEquals(List.of("ARMOR_STAND", "ZOMBIE"), write("all"));
    }

    @Test
    void writeSkipDecorationsKeepsOthers() throws IOException {
        spawnSamples();
        assertEquals(List.of("ZOMBIE"), write("nodeco", "--skipDecorations"));
    }

    @Test
    void writeSkipEntitiesKeepsDecorations() throws IOException {
        spawnSamples();
        assertEquals(List.of("ARMOR_STAND"), write("noent", "--skipEntities"));
    }

    @Test
    void writeWithBothFlagsSavesNoEntities() throws IOException {
        spawnSamples();
        assertEquals(List.of(), write("none", "--skipDecorations", "--skipEntities"));
    }

    @Test
    void writeNeverSavesThePlayer() throws IOException {
        assertEquals(List.of(), write("empty"));
    }

    // --- paste ---

    @Test
    void pasteWithoutFlagsSpawnsAllEntities() throws IOException {
        assertEquals(List.of("ARMOR_STAND", "ZOMBIE"), paste(writeSample()));
    }

    @Test
    void pasteSkipDecorationsKeepsOthers() throws IOException {
        assertEquals(List.of("ZOMBIE"), paste(writeSample(), "--skipDecorations"));
    }

    @Test
    void pasteSkipEntitiesKeepsDecorations() throws IOException {
        assertEquals(List.of("ARMOR_STAND"), paste(writeSample(), "--skipEntities"));
    }

    @Test
    void pasteWithBothFlagsSpawnsNoEntities() throws IOException {
        assertEquals(List.of(), paste(writeSample(), "--skipDecorations", "--skipEntities"));
    }
}
