package com.desoi.structra.service.entityhandler;

import com.desoi.structra.model.Position;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NonEntityTest {

    private static ObjectNode node(String attachedFace) {
        ObjectNode node = JsonNodeFactory.instance.objectNode();
        if (attachedFace != null) node.put("AttachedFace", attachedFace);
        return node;
    }

    @Test
    void hangingDependsOnTheBlockOfItsAttachedFace() {
        List<Position> dependencies = NonEntity.hangingDependencies(node("SOUTH"));

        assertEquals(1, dependencies.size());
        assertEquals("0,0,1", dependencies.get(0).separatedByComma());
    }

    @Test
    void hangingOnTheCeilingDependsOnTheBlockAbove() {
        assertEquals("0,1,0", NonEntity.hangingDependencies(node("UP")).get(0).separatedByComma());
    }

    @Test
    void noAttachedFaceMeansNoExtraDependency() {
        assertTrue(NonEntity.hangingDependencies(node(null)).isEmpty());
    }

    @Test
    void unknownAttachedFaceMeansNoExtraDependency() {
        assertTrue(NonEntity.hangingDependencies(node("SIDEWAYS")).isEmpty());
    }
}
