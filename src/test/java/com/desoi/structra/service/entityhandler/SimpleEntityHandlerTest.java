package com.desoi.structra.service.entityhandler;

import com.desoi.structra.Structra;
import com.desoi.structra.testutil.EntityTestWorld;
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
}
