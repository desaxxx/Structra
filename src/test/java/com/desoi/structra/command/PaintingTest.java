package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.Cache;
import com.desoi.structra.service.entity.PaintingHandler;
import com.desoi.structra.testutil.EntityTestWorld;
import com.desoi.structra.testutil.Ticks;
import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Art;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Painting;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Write/paste of paintings. The structure is 5x4x2 at (0, 64, 0): a stone wall filling z = 1 and the painting in
 * front of it, hung from (2, 65, 0) and facing north. In the block order the wall comes after the painting's block.
 */
class PaintingTest {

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
        player.teleport(new Location(world, 0, 64, 0));
        Cache.getSelections(player).setPosition1(new Position(0, 64, 0, "world"));
        Cache.getSelections(player).setPosition2(new Position(4, 67, 1, "world"));
        clearAround(0, 64, 0);
        clearAround(100, 64, 100);
        for (int x = 0; x <= 4; x++)
            for (int y = 64; y <= 67; y++)
                world.getBlockAt(x, y, 1).setType(Material.STONE);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private void clearAround(int x, int y, int z) {
        for (int dx = -2; dx <= 6; dx++)
            for (int dy = -1; dy <= 4; dy++)
                for (int dz = -2; dz <= 6; dz++)
                    world.getBlockAt(x + dx, y + dy, z + dz).setType(Material.AIR);
    }

    private static Art art(String key) {
        Art art = Registry.ART.get(NamespacedKey.minecraft(key));
        assertNotNull(art, key);
        return art;
    }

    private Painting spawnPainting(String artKey) {
        Painting painting = (Painting) world.spawnEntity(new Location(world, 2.5, 65.5, 0.5), EntityType.PAINTING);
        painting.setArt(art(artKey), true);
        assertEquals(BlockFace.NORTH, painting.getFacing(), "precondition: painting hangs on the wall");
        assertTrue(EntityTestWorld.wasSupportedWhenHung(painting), "precondition: wall behind the whole painting");
        return painting;
    }

    private void drainMessages() {
        String message;
        while ((message = player.nextMessage()) != null) messages.add(message);
    }

    private JsonNode write() throws IOException {
        player.performCommand("structra write painting -b 1000");
        File file = new File(plugin.getSavesFolder(), "painting" + Structra.FILE_EXTENSION);
        Ticks.runUntil(server, file::exists);
        for (Entity e : new ArrayList<>(world.getEntities())) {
            if (e.getType() != EntityType.PLAYER) e.remove();
        }
        return JsonHelper.OBJECT_MAPPER.readTree(file);
    }

    private JsonNode savedPainting(JsonNode root) {
        List<JsonNode> paintings = new ArrayList<>();
        root.path("Entities").forEach(list -> list.forEach(paintings::add));
        assertEquals(1, paintings.size(), "saved entities: " + root.path("Entities"));
        return paintings.get(0);
    }

    private List<Painting> paste(String... flags) {
        drainMessages();
        messages.clear();
        player.teleport(new Location(world, 100, 64, 100));
        player.performCommand(("structra paste painting -b 1000 --skipHistory " + String.join(" ", flags)).trim());
        Ticks.runUntil(server, () -> {
            drainMessages();
            return messages.stream().anyMatch(m -> m.contains("Pasted '"));
        });
        List<Painting> paintings = new ArrayList<>();
        for (Entity e : world.getEntities()) {
            if (e.isValid() && e instanceof Painting painting && e.getLocation().getX() >= 50) paintings.add(painting);
        }
        return paintings;
    }

    @Test
    void writeSavesArtSizeAndAttachedFace() throws IOException {
        spawnPainting("wither");

        JsonNode saved = savedPainting(write());

        assertEquals("PAINTING", saved.path("Type").asText());
        assertEquals("minecraft:wither", saved.path("Art").asText(), "saved: " + saved);
        assertEquals(2, saved.path("Width").asInt(), "saved: " + saved);
        assertEquals(2, saved.path("Height").asInt(), "saved: " + saved);
        assertEquals("SOUTH", saved.path("AttachedFace").asText(), "saved: " + saved);
    }

    @ParameterizedTest
    @ValueSource(strings = {"kebab", "pool", "wither", "skeleton"})
    void pasteRestoresArtFacingAndPlace(String artKey) throws IOException {
        Painting original = spawnPainting(artKey);
        Location expected = original.getLocation().add(100, 0, 100);
        write();

        List<Painting> pasted = paste();

        assertEquals(1, pasted.size());
        Painting painting = pasted.get(0);
        assertEquals(art(artKey), painting.getArt());
        assertEquals(BlockFace.NORTH, painting.getFacing());
        assertEquals(expected.getX(), painting.getLocation().getX(), 1e-6, "x");
        assertEquals(expected.getY(), painting.getLocation().getY(), 1e-6, "y");
        assertEquals(expected.getZ(), painting.getLocation().getZ(), 1e-6, "z");
        assertTrue(EntityTestWorld.wasSupportedWhenHung(painting), "painting spawned before its whole wall was placed");
    }

    @ParameterizedTest
    @ValueSource(strings = {"kebab", "pool", "wither", "skeleton"})
    void pasteRestoresThePlaceOnASouthFacingWall(String artKey) throws IOException {
        for (int x = 0; x <= 4; x++)
            for (int y = 64; y <= 67; y++) {
                world.getBlockAt(x, y, 1).setType(Material.AIR);
                world.getBlockAt(x, y, 0).setType(Material.STONE);
            }
        Painting original = (Painting) world.spawnEntity(new Location(world, 2.5, 65.5, 1.5), EntityType.PAINTING);
        original.setArt(art(artKey), true);
        assertEquals(BlockFace.SOUTH, original.getFacing(), "precondition: painting hangs on the north wall");
        assertTrue(EntityTestWorld.wasSupportedWhenHung(original), "precondition: wall behind the whole painting");
        Location expected = original.getLocation().add(100, 0, 100);
        write();

        List<Painting> pasted = paste();

        assertEquals(1, pasted.size());
        Painting painting = pasted.get(0);
        assertEquals(BlockFace.SOUTH, painting.getFacing());
        assertEquals(expected.getX(), painting.getLocation().getX(), 1e-6, "x");
        assertEquals(expected.getY(), painting.getLocation().getY(), 1e-6, "y");
        assertEquals(expected.getZ(), painting.getLocation().getZ(), 1e-6, "z");
        assertTrue(EntityTestWorld.wasSupportedWhenHung(painting), "painting spawned before its whole wall was placed");
    }

    @ParameterizedTest
    @ValueSource(strings = {"pool", "skeleton"})
    void rotatedPasteHangsOnTheRotatedWall(String artKey) throws IOException {
        spawnPainting(artKey);
        write();

        List<Painting> pasted = paste("--rotate", "90");

        assertEquals(1, pasted.size());
        assertEquals(BlockFace.EAST, pasted.get(0).getFacing());
        assertEquals(art(artKey), pasted.get(0).getArt());
        assertTrue(EntityTestWorld.wasSupportedWhenHung(pasted.get(0)), "painting is not on the rotated wall");
    }

    private static Set<String> dependencies(String attachedFace, int width, int height) {
        ObjectNode node = JsonHelper.OBJECT_MAPPER.createObjectNode();
        node.put("AttachedFace", attachedFace);
        node.put("Width", width);
        node.put("Height", height);
        Set<String> dependencies = new HashSet<>();
        new PaintingHandler().blockDependencies(node).forEach(p -> dependencies.add(p.separatedByComma()));
        return dependencies;
    }

    private static Set<String> wall(int minA, int maxA, int minY, int maxY, boolean alongX, int depth) {
        Set<String> wall = new HashSet<>();
        for (int a = minA; a <= maxA; a++)
            for (int y = minY; y <= maxY; y++)
                wall.add(alongX ? a + "," + y + "," + depth : depth + "," + y + "," + a);
        return wall;
    }

    @Test
    void paintingDependsOnExactlyTheBlocksBehindIt() {
        assertEquals(wall(0, 0, 0, 0, true, 1), dependencies("SOUTH", 1, 1));
        assertEquals(wall(0, 0, -1, 0, true, 1), dependencies("SOUTH", 1, 2));
        assertEquals(wall(-1, 0, 0, 0, true, -1), dependencies("NORTH", 2, 1));
        assertEquals(wall(-1, 0, -1, 0, true, 1), dependencies("SOUTH", 2, 2));
        assertEquals(wall(-2, 1, -1, 0, true, -1), dependencies("NORTH", 4, 2));
        assertEquals(wall(-2, 1, -1, 1, true, 1), dependencies("SOUTH", 4, 3));
        assertEquals(wall(-2, 1, -2, 1, true, 1), dependencies("SOUTH", 4, 4));
        assertEquals(wall(-2, 1, -1, 1, false, -1), dependencies("WEST", 4, 3));
        assertEquals(wall(-1, 0, -1, 0, false, 1), dependencies("EAST", 2, 2));
    }

    @Test
    void paintingWithoutSizeDependsOnTheBlockBehindIt() {
        ObjectNode node = JsonHelper.OBJECT_MAPPER.createObjectNode();
        node.put("AttachedFace", "WEST");

        List<Position> dependencies = new PaintingHandler().blockDependencies(node);

        assertEquals(1, dependencies.size());
        assertEquals("-1,0,0", dependencies.get(0).separatedByComma());
    }
}
