package com.desoi.structra.loader;

import com.desoi.structra.Structra;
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

/** The 2.0-beta2 constructor of {@link StructureLoader} still pastes like 2.0-beta2 did. */
class StructureLoaderConstructorTest {

    /** Block at (x, y, z) of the 2x2x2 structure is {@code BLOCKS[x + 2y + 4z]}. */
    private static final Material[] BLOCKS = {
            Material.STONE, Material.DIRT, Material.OAK_PLANKS, Material.COBBLESTONE,
            Material.SAND, Material.GRAVEL, Material.GLASS, Material.BRICKS
    };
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
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private File writeStructure() throws IOException {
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
        ArrayNode blockData = root.putArray("BlockData");
        for (int i = 0; i < BLOCKS.length; i++) {
            palette.put(BLOCKS[i].getKey().toString(), i);
            blockData.add(i);
        }
        root.putObject("TileEntities");
        root.putObject("Entities");
        File file = new File(plugin.getSavesFolder(), "sample" + Structra.FILE_EXTENSION);
        JsonHelper.OBJECT_MAPPER.writeValue(file, root);
        return file;
    }

    @Test
    void beta2ConstructorPastesWithoutRotationAndWithAllEntities() throws IOException {
        StructureFile file = new StructureFile(writeStructure());
        StructureLoader loader = new StructureLoader(file, player, 0, 1, 1000, new Location(world, 30, 64, 30), BlockTraversalOrder.DEFAULT);

        assertEquals(Rotation.NONE, loader.getRotation());
        assertSame(EntityOptions.ALL, loader.getEntityOptions());
        Position min = loader.getMinPosition();
        assertEquals(List.of(30, 64, 30), List.of(min.getX(), min.getY(), min.getZ()));

        loader.createPasteTask().execute();
        List<String> messages = new ArrayList<>();
        Ticks.runUntil(server, () -> {
            String message;
            while ((message = player.nextMessage()) != null) messages.add(message);
            return messages.stream().anyMatch(m -> m.contains("Pasted '"));
        });

        for (int z = 0; z < SIZE; z++)
            for (int y = 0; y < SIZE; y++)
                for (int x = 0; x < SIZE; x++)
                    assertEquals(BLOCKS[x + SIZE * y + SIZE * SIZE * z], world.getBlockAt(30 + x, 64 + y, 30 + z).getType(),
                            "block at offset " + x + "," + y + "," + z);
    }
}
