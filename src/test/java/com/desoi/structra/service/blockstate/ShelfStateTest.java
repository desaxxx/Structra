package com.desoi.structra.service.blockstate;

import com.desoi.structra.Structra;
import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Shelf;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Loading shelves. The nodes are built by hand, without the tile state, since MockBukkit cannot serialize a
 * persistent data container (so {@link ShelfState#save} cannot run here).
 */
class ShelfStateTest {

    private final ShelfState handler = new ShelfState();
    private World world;

    @BeforeEach
    void setUp() {
        ServerMock server = MockBukkit.mock();
        MockBukkit.load(Structra.class);
        world = server.addSimpleWorld("world");
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private static ObjectNode items() {
        ObjectNode items = JsonHelper.OBJECT_MAPPER.createObjectNode();
        items.put("0", JsonHelper.serializeItemStack(new ItemStack(Material.IRON_AXE)));
        items.put("2", JsonHelper.serializeItemStack(new ItemStack(Material.BEEF, 5)));
        return items;
    }

    private Inventory pasted(ObjectNode node) {
        Block block = world.getBlockAt(0, 64, 0);
        block.setType(Material.OAK_SHELF);
        handler.loadTo((Shelf) block.getState(), node);
        return ((Shelf) block.getState()).getInventory();
    }

    private static void assertShelfItems(Inventory inventory) {
        assertEquals(new ItemStack(Material.IRON_AXE), inventory.getItem(0));
        assertNull(inventory.getItem(1));
        assertEquals(new ItemStack(Material.BEEF, 5), inventory.getItem(2));
    }

    @Test
    void itemsUnderInventoryAreLoaded() {
        ObjectNode node = JsonHelper.OBJECT_MAPPER.createObjectNode();
        node.put("Type", "ShelfState");
        JsonHelper.getOrCreate(node, "Inventory").set("Items", items());

        assertShelfItems(pasted(node));
    }

    @Test
    void itemsAtTheTopLevelOfOlderFilesAreLoaded() {
        ObjectNode node = JsonHelper.OBJECT_MAPPER.createObjectNode();
        node.put("Type", "ShelfState");
        node.set("Items", items());

        assertShelfItems(pasted(node));
    }

    @Test
    void shelfWithoutItemsStaysEmpty() {
        ObjectNode node = JsonHelper.OBJECT_MAPPER.createObjectNode();
        node.put("Type", "ShelfState");
        JsonHelper.getOrCreate(node, "Inventory").set("Items", JsonHelper.OBJECT_MAPPER.createObjectNode());

        Inventory inventory = pasted(node);
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            assertNull(inventory.getItem(slot), "slot " + slot);
        }
    }
}
