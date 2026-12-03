package com.desoi.structra.loader;

import com.desoi.structra.model.Rotation;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** How a rotated paste turns the item inside an item frame. */
class ItemRotationTest {

    private static String rotate(String itemRotation, BlockFace attachedFace, boolean map, Rotation rotation) {
        return StructurePasteTask.rotateItemRotation(itemRotation, attachedFace, map, rotation);
    }

    @Test
    void floorFrameTurnsTwoStepsPerQuarterTurn() {
        assertEquals("CLOCKWISE", rotate("NONE", BlockFace.DOWN, false, Rotation.CW_90));
        assertEquals("FLIPPED", rotate("NONE", BlockFace.DOWN, false, Rotation.CW_180));
        assertEquals("COUNTER_CLOCKWISE", rotate("NONE", BlockFace.DOWN, false, Rotation.CW_270));
        assertEquals("CLOCKWISE_135", rotate("CLOCKWISE_45", BlockFace.DOWN, false, Rotation.CW_90));
    }

    @Test
    void ceilingFrameTurnsTheOtherWay() {
        assertEquals("COUNTER_CLOCKWISE", rotate("NONE", BlockFace.UP, false, Rotation.CW_90));
        assertEquals("FLIPPED", rotate("NONE", BlockFace.UP, false, Rotation.CW_180));
        assertEquals("CLOCKWISE", rotate("NONE", BlockFace.UP, false, Rotation.CW_270));
    }

    @Test
    void rotationWrapsAround() {
        assertEquals("CLOCKWISE_45", rotate("COUNTER_CLOCKWISE_45", BlockFace.DOWN, false, Rotation.CW_90));
        assertEquals("COUNTER_CLOCKWISE_45", rotate("CLOCKWISE_45", BlockFace.UP, false, Rotation.CW_90));
    }

    @Test
    void mapTurnsOneStepPerQuarterTurn() {
        assertEquals("CLOCKWISE_45", rotate("NONE", BlockFace.DOWN, true, Rotation.CW_90));
        assertEquals("CLOCKWISE", rotate("NONE", BlockFace.DOWN, true, Rotation.CW_180));
        assertEquals("COUNTER_CLOCKWISE_45", rotate("NONE", BlockFace.UP, true, Rotation.CW_90));
    }

    @Test
    void wallFrameKeepsItsRotation() {
        for (BlockFace wall : new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
            assertEquals("CLOCKWISE_45", rotate("CLOCKWISE_45", wall, false, Rotation.CW_90), wall.name());
        }
    }

    @Test
    void unrotatedPasteAndUnknownNamesAreLeftAlone() {
        assertEquals("CLOCKWISE_45", rotate("CLOCKWISE_45", BlockFace.DOWN, false, Rotation.NONE));
        assertEquals("SIDEWAYS", rotate("SIDEWAYS", BlockFace.DOWN, false, Rotation.CW_90));
    }
}
