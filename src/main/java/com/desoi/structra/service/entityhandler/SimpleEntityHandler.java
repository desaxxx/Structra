package com.desoi.structra.service.entityhandler;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;

public class SimpleEntityHandler extends GenericEntityHandler<Entity> {

    private static final boolean HAS_RANDOMIZE_DATA = hasRandomizeData(); // 1.18~

    private final EntityType type;

    public SimpleEntityHandler(EntityType type) {
        this.type = type;
    }

    private static boolean hasRandomizeData() {
        try {
            World.class.getMethod("spawnEntity", Location.class, EntityType.class, boolean.class);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    @Override
    protected @Nullable Entity spawnAndLoad0(Location location, ObjectNode node) {
        if (HAS_RANDOMIZE_DATA) {
            return location.getWorld().spawnEntity(location, type, false);
        }
        Entity entity = location.getWorld().spawnEntity(location, type);
        undoRandomSpawn(entity);
        return entity;
    }

    /**
     * Without {@code randomizeData = false} (1.17) a spawned mob can come with a jockey vehicle or passengers and random
     * equipment. Those extra entities would be neither tagged nor listed for undo, so they are removed; the equipment is
     * cleared since the saved entity does not carry any.
     */
    static void undoRandomSpawn(@NotNull Entity entity) {
        Entity vehicle = entity.getVehicle();
        if (vehicle != null) {
            entity.leaveVehicle();
            vehicle.remove();
        }
        for (Entity passenger : new ArrayList<>(entity.getPassengers())) {
            entity.removePassenger(passenger);
            passenger.remove();
        }
        if (entity instanceof LivingEntity living) {
            EntityEquipment equipment = living.getEquipment();
            if (equipment != null) equipment.clear();
        }
    }
}
