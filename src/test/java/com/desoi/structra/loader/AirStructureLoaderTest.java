package com.desoi.structra.loader;

import com.desoi.structra.Structra;
import com.desoi.structra.model.BlockTraversalOrder;
import com.desoi.structra.model.Position;
import com.desoi.structra.model.Rotation;
import com.desoi.structra.model.StructraException;
import com.desoi.structra.service.entityhandler.EntityOptions;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.junit.jupiter.api.Assertions.*;

/** {@link StructureLoader} with an {@link AirStructureFile}: positions only, no block list, no paste. */
class AirStructureLoaderTest {

    private ServerMock server;
    private World world;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        MockBukkit.load(Structra.class);
        world = server.addSimpleWorld("world");
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private StructureLoader loader() {
        AirStructureFile area = AirStructureFile.between(world, new Position(4, 70, 6), new Position(2, 68, 3));
        return new StructureLoader(area, server.getConsoleSender(), 0, 20, 500, new Location(world, 2, 68, 3),
                BlockTraversalOrder.DEFAULT, Rotation.NONE, EntityOptions.ALL);
    }

    @Test
    void coversTheAreaWithoutABlockList() {
        StructureLoader loader = loader();

        assertEquals("world (2,68,3)-(4,70,6)", loader.getStructureFile().getFile().getName());
        assertEquals("2,68,3", loader.getMinPosition().separatedByComma());
        assertEquals("4,70,6", loader.getMaxPosition().separatedByComma());
        assertEquals(3 * 3 * 4, loader.getPositions().size());
        assertEquals("2,68,3", loader.getPositions().get(0).separatedByComma());
        assertEquals("3,68,3", loader.getPositions().get(1).separatedByComma(), "x first, as in the default order");
        assertTrue(loader.getReorderedBlockDataNode().isEmpty());
    }

    @Test
    void canBeClearedButNotPasted() {
        StructureLoader loader = loader();

        assertNotNull(loader.createClearTask());
        assertThrows(StructraException.class, loader::createPasteTask);
    }
}
