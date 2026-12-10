package com.desoi.structra.loader;

import com.desoi.structra.model.Position;
import com.desoi.structra.model.StructraException;
import com.desoi.structra.writer.StructureWriter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AirStructureFileTest {

    @Test
    void isOnlyASizeWithoutBlocksOrExtras() {
        AirStructureFile file = new AirStructureFile("area", 3, 2, 4);

        assertEquals("area", file.getFile().getName());
        assertEquals(StructureWriter.WRITER_VERSION, file.getVersion());
        assertEquals(3, file.getXSize());
        assertEquals(2, file.getYSize());
        assertEquals(4, file.getZSize());
        assertEquals(new Position(0, 0, 0).separatedByComma(), file.getRelative().separatedByComma());
        assertTrue(file.getPaletteNode().isEmpty(), "every block is air, so no palette");
        assertTrue(file.getBlockDataNode().isEmpty(), "every block is air, so no block list");
        assertTrue(file.getTileEntitiesNode().isEmpty());
        assertTrue(file.getEntitiesNode().isEmpty());
        assertFalse(file.isHistoryFile());
        assertFalse(file.isLegacyLayout());
    }

    @Test
    void aLargeAreaHoldsNoBlocks() {
        AirStructureFile file = new AirStructureFile("area", 1000, 300, 1000);

        assertTrue(file.getBlockDataNode().isEmpty());
        assertFalse(file.isLegacyLayout());
    }

    @Test
    void refusesEmptyAndTooLargeAreas() {
        assertThrows(StructraException.class, () -> new AirStructureFile("area", 0, 1, 1));
        assertThrows(StructraException.class, () -> new AirStructureFile("area", 2000, 2000, 2000));
    }
}
