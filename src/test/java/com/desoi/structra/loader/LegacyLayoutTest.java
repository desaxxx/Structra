package com.desoi.structra.loader;

import com.desoi.structra.Structra;
import com.desoi.structra.history.HistoryFile;
import com.desoi.structra.model.BlockTraversalOrder;
import com.desoi.structra.model.Position;
import com.desoi.structra.model.Rotation;
import com.desoi.structra.service.entityhandler.EntityOptions;
import com.desoi.structra.testutil.Ticks;
import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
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

/**
 * Files written by 2.0-beta2 hold one extra layer past the maximum corner on every axis, laid out with strides of
 * {@code size + 1}. Saves are pasted without that layer, histories with it (the beta2 paste changed it too).
 */
class LegacyLayoutTest {

    /** Block at (x, y, z) of the 2x2x2 selection is {@code SELECTION[x + 2y + 4z]}. */
    private static final Material[] SELECTION = {
            Material.STONE, Material.DIRT, Material.OAK_PLANKS, Material.COBBLESTONE,
            Material.SAND, Material.GRAVEL, Material.GLASS, Material.BRICKS
    };
    private static final Material EXTRA = Material.GOLD_BLOCK;
    private static final int SIZE = 2;

    private ServerMock server;
    private Structra plugin;
    private PlayerMock player;
    private World world;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(Structra.class);
        world = server.addSimpleWorld("world");
        player = server.addPlayer();
        player.setOp(true);
        player.teleport(new Location(world, 10, 64, 10));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    // --- helpers ---

    /** Root of a beta2 file: Size is the selection, BlockData walks (SIZE + 1)^3 blocks, x fastest. */
    private static ObjectNode beta2Root() {
        ObjectNode root = JsonHelper.OBJECT_MAPPER.createObjectNode();
        root.put("Version", "2");
        ObjectNode size = root.putObject("Size");
        size.put("x", SIZE);
        size.put("y", SIZE);
        size.put("z", SIZE);
        size.put("Total", SIZE * SIZE * SIZE);
        ObjectNode relative = root.putObject("Relative");
        relative.put("x", 0);
        relative.put("y", 0);
        relative.put("z", 0);
        ObjectNode palette = root.putObject("Palette");
        for (int i = 0; i < SELECTION.length; i++) palette.put(SELECTION[i].getKey().toString(), i);
        palette.put(EXTRA.getKey().toString(), SELECTION.length);
        ArrayNode blockData = root.putArray("BlockData");
        for (int k = 0; k <= SIZE; k++) {
            for (int j = 0; j <= SIZE; j++) {
                for (int i = 0; i <= SIZE; i++) {
                    boolean extra = i == SIZE || j == SIZE || k == SIZE;
                    blockData.add(extra ? SELECTION.length : i + SIZE * j + SIZE * SIZE * k);
                }
            }
        }
        root.putObject("TileEntities");
        root.putObject("Entities");
        return root;
    }

    private static File writeFile(File folder, String name, ObjectNode root) throws IOException {
        File file = new File(folder, name + Structra.FILE_EXTENSION);
        JsonHelper.OBJECT_MAPPER.writeValue(file, root);
        return file;
    }

    private void waitForPaste() {
        List<String> messages = new ArrayList<>();
        Ticks.runUntil(server, () -> {
            String message;
            while ((message = player.nextMessage()) != null) messages.add(message);
            return messages.stream().anyMatch(m -> m.contains("Pasted '"));
        });
    }

    private void fill(int x, int y, int z, int size, Material material) {
        for (int i = 0; i < size; i++)
            for (int j = 0; j < size; j++)
                for (int k = 0; k < size; k++)
                    world.getBlockAt(x + i, y + j, z + k).setType(material);
    }

    private void assertSelection(int ox, int oy, int oz) {
        for (int z = 0; z < SIZE; z++) {
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    assertEquals(SELECTION[x + SIZE * y + SIZE * SIZE * z], world.getBlockAt(ox + x, oy + y, oz + z).getType(),
                            "block at offset " + x + "," + y + "," + z);
                }
            }
        }
    }

    // --- tests ---

    @Test
    void recognisesOnlyTheBeta2BlockCount() {
        assertTrue(StructureFile.isLegacyLayout(27, 2, 2, 2));
        assertFalse(StructureFile.isLegacyLayout(8, 2, 2, 2));
        assertTrue(StructureFile.isLegacyLayout(8, 1, 1, 1));
        assertFalse(StructureFile.isLegacyLayout(1, 1, 1, 1));
        assertFalse(StructureFile.isLegacyLayout(0, 0, 0, 0));
        assertTrue(StructureFile.isLegacyLayout(2 * 4 * 6, 1, 3, 5));
    }

    @Test
    void trimKeepsTheSelectionInCurrentOrder() {
        ArrayNode trimmed = StructureFile.trimLegacyLayer((ArrayNode) beta2Root().get("BlockData"), SIZE, SIZE, SIZE);
        assertEquals(SIZE * SIZE * SIZE, trimmed.size());
        for (int i = 0; i < trimmed.size(); i++) assertEquals(i, trimmed.get(i).asInt());
    }

    @Test
    void currentFilesAreNotLegacy() throws IOException {
        ObjectNode root = beta2Root();
        ArrayNode blockData = root.putArray("BlockData");
        for (int i = 0; i < SIZE * SIZE * SIZE; i++) blockData.add(i);
        StructureFile file = new StructureFile(writeFile(plugin.getSavesFolder(), "current", root));

        assertFalse(file.isLegacyLayout());
        assertEquals(SIZE * SIZE * SIZE, file.getBlockDataNode().size());
        assertEquals(SIZE, file.getXSize());
    }

    @Test
    void beta2SaveIsPastedWithoutItsExtraLayer() throws IOException {
        File saved = writeFile(plugin.getSavesFolder(), "legacy", beta2Root());
        StructureFile file = new StructureFile(saved);
        assertTrue(file.isLegacyLayout());
        assertEquals(SIZE, file.getXSize());
        assertEquals(SIZE * SIZE * SIZE, file.getBlockDataNode().size());

        fill(10, 64, 10, SIZE + 1, Material.AIR);
        player.performCommand("structra paste legacy 1000 --skipHistory");
        waitForPaste();

        assertSelection(10, 64, 10);
        for (int i = 0; i <= SIZE; i++) {
            for (int j = 0; j <= SIZE; j++) {
                assertEquals(Material.AIR, world.getBlockAt(10 + SIZE, 64 + i, 10 + j).getType());
                assertEquals(Material.AIR, world.getBlockAt(10 + i, 64 + SIZE, 10 + j).getType());
                assertEquals(Material.AIR, world.getBlockAt(10 + i, 64 + j, 10 + SIZE).getType());
            }
        }
    }

    @Test
    void beta2HistoryUndoRestoresTheExtraLayer() throws IOException {
        ObjectNode root = beta2Root();
        ObjectNode origin = root.putObject("Origin");
        origin.put("x", 20);
        origin.put("y", 64);
        origin.put("z", 20);
        origin.put("world", "world");
        writeFile(plugin.getHistoryFolder(), "history_legacy", root);
        HistoryFile history = new HistoryFile(new File(plugin.getHistoryFolder(), "history_legacy" + Structra.FILE_EXTENSION));
        assertTrue(history.isLegacyLayout());
        assertEquals(SIZE + 1, history.getXSize());

        fill(20, 64, 20, SIZE + 1, Material.DIAMOND_BLOCK);
        player.performCommand("structra pasteHistory history_legacy 1000");
        waitForPaste();

        assertSelection(20, 64, 20);
        for (int i = 0; i <= SIZE; i++) {
            for (int j = 0; j <= SIZE; j++) {
                assertEquals(EXTRA, world.getBlockAt(20 + SIZE, 64 + i, 20 + j).getType());
                assertEquals(EXTRA, world.getBlockAt(20 + i, 64 + SIZE, 20 + j).getType());
                assertEquals(EXTRA, world.getBlockAt(20 + i, 64 + j, 20 + SIZE).getType());
            }
        }
    }

    @Test
    void beta2ConstructorPastesWithoutRotationAndWithAllEntities() throws IOException {
        StructureFile file = new StructureFile(writeFile(plugin.getSavesFolder(), "legacy", beta2Root()));
        StructureLoader loader = new StructureLoader(file, player, 0, 1, 1000, new Location(world, 30, 64, 30), BlockTraversalOrder.DEFAULT);

        assertEquals(Rotation.NONE, loader.getRotation());
        assertSame(EntityOptions.ALL, loader.getEntityOptions());
        Position min = loader.getMinPosition();
        assertEquals(List.of(30, 64, 30), List.of(min.getX(), min.getY(), min.getZ()));

        loader.createPasteTask().execute();
        waitForPaste();
        assertSelection(30, 64, 30);
    }
}
