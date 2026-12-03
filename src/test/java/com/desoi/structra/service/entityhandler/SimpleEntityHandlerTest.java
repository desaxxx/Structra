package com.desoi.structra.service.entityhandler;

import com.desoi.structra.Structra;
import com.desoi.structra.testutil.EntityTestWorld;
import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.junit.jupiter.api.Assertions.*;

/** The 1.17 cleanup of a randomized mob spawn (no {@code randomizeData = false} there). */
class SimpleEntityHandlerTest {

    private World world;

    @BeforeEach
    void setUp() {
        ServerMock server = MockBukkit.mock();
        MockBukkit.load(Structra.class);
        world = EntityTestWorld.add(server, "world");
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void undoRandomSpawnRemovesJockeyAndPassengersAndClearsEquipment() {
        Location location = new Location(world, 0.5, 64, 0.5);
        Zombie zombie = (Zombie) world.spawnEntity(location, EntityType.ZOMBIE);
        Entity chicken = world.spawnEntity(location, EntityType.CHICKEN);
        Entity passenger = world.spawnEntity(location, EntityType.CHICKEN);
        chicken.addPassenger(zombie);
        zombie.addPassenger(passenger);
        zombie.getEquipment().setHelmet(new ItemStack(Material.IRON_HELMET));

        SimpleEntityHandler.undoRandomSpawn(zombie);

        assertTrue(zombie.isValid());
        assertNull(zombie.getVehicle());
        assertFalse(chicken.isValid());
        assertFalse(passenger.isValid());
        assertTrue(zombie.getPassengers().isEmpty());
        assertTrue(zombie.getEquipment().getHelmet() == null || zombie.getEquipment().getHelmet().getType().isAir());
    }

    @Test
    void genericFieldsArePastedAsSaved() {
        Zombie original = (Zombie) world.spawnEntity(new Location(world, 0.5, 64, 0.5), EntityType.ZOMBIE);
        original.setCustomName("Bob");
        original.setCustomNameVisible(true);
        original.setGlowing(true);
        original.setGravity(false);
        original.setInvulnerable(true);
        original.setSilent(true);
        original.setAI(false);
        original.setCanPickupItems(true);
        original.setMaximumAir(123);

        IEntityHandler<Entity> handler = EntityService.getHandler(EntityType.ZOMBIE);
        assertInstanceOf(SimpleEntityHandler.class, handler);
        ObjectNode node = JsonHelper.OBJECT_MAPPER.createObjectNode();
        handler.save(original, node);
        Zombie pasted = (Zombie) handler.spawnAndLoad(new Location(world, 10.5, 64, 10.5), node);

        assertNotNull(pasted);
        assertNotSame(original, pasted);
        assertEquals("Bob", pasted.getCustomName());
        assertTrue(pasted.isCustomNameVisible());
        assertTrue(pasted.isGlowing());
        assertFalse(pasted.hasGravity());
        assertTrue(pasted.isInvulnerable());
        assertTrue(pasted.isSilent());
        assertFalse(pasted.hasAI());
        assertTrue(pasted.getCanPickupItems());
        assertEquals(123, pasted.getMaximumAir());
    }

    @Test
    void defaultsArePastedAsDefaults() {
        Zombie original = (Zombie) world.spawnEntity(new Location(world, 0.5, 64, 0.5), EntityType.ZOMBIE);
        IEntityHandler<Entity> handler = EntityService.getHandler(EntityType.ZOMBIE);
        ObjectNode node = JsonHelper.OBJECT_MAPPER.createObjectNode();
        handler.save(original, node);
        assertFalse(node.has("CustomName"));

        Zombie pasted = (Zombie) handler.spawnAndLoad(new Location(world, 10.5, 64, 10.5), node);

        assertNotNull(pasted);
        assertNull(pasted.getCustomName());
        assertFalse(pasted.isGlowing());
        assertTrue(pasted.hasGravity());
        assertTrue(pasted.hasAI());
    }
}
