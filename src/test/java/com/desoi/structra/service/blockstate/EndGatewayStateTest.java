package com.desoi.structra.service.blockstate;

import com.desoi.structra.Structra;
import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.EndGateway;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Loading end gateways. The nodes are built the way {@link EndGatewayState#save} writes them (without the tile
 * state, since MockBukkit cannot serialize a persistent data container).
 */
class EndGatewayStateTest {

    private final EndGatewayState handler = new EndGatewayState();
    private World world;
    private World otherWorld;

    @BeforeEach
    void setUp() {
        ServerMock server = MockBukkit.mock();
        MockBukkit.load(Structra.class);
        world = server.addSimpleWorld("world");
        // simple worlds all share the overworld key, and exits are saved by world key
        WorldMock other = new WorldMock(WorldCreator.ofKey(new NamespacedKey("structra", "other")));
        server.addWorld(other);
        otherWorld = other;
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private static ObjectNode savedNode(@Nullable Location exitLocation) {
        ObjectNode node = JsonHelper.OBJECT_MAPPER.createObjectNode();
        node.put("Type", "EndGatewayState");
        node.put("Age", 5000);
        node.put("ExactTeleport", true);
        node.set("ExitLocation", JsonHelper.OBJECT_MAPPER.valueToTree(exitLocation == null ? null : exitLocation.serialize()));
        return node;
    }

    private EndGateway pasted(ObjectNode node) {
        Block block = world.getBlockAt(0, 64, 0);
        block.setType(Material.END_GATEWAY);
        handler.loadTo((EndGateway) block.getState(), node);
        return (EndGateway) block.getState();
    }

    @Test
    void gatewayWithoutExitKeepsItsAgeAndExactTeleport() {
        ObjectNode node = savedNode(null);
        assertTrue(node.get("ExitLocation").isNull());

        EndGateway gateway = pasted(node);

        assertEquals(5000, gateway.getAge());
        assertTrue(gateway.isExactTeleport());
        assertNull(gateway.getExitLocation());
    }

    @Test
    void exitInTheSameWorldIsRestored() {
        EndGateway gateway = pasted(savedNode(new Location(world, 10, 70, -5)));

        assertEquals(5000, gateway.getAge());
        assertEquals(new Location(world, 10, 70, -5), gateway.getExitLocation());
    }

    @Test
    void exitInAnotherWorldIsLeftOutInsteadOfFailingTheLoad() {
        ObjectNode node = savedNode(new Location(otherWorld, 10, 70, -5));

        EndGateway gateway = assertDoesNotThrow(() -> pasted(node));

        assertEquals(5000, gateway.getAge());
        assertTrue(gateway.isExactTeleport());
        assertNull(gateway.getExitLocation());
    }
}
