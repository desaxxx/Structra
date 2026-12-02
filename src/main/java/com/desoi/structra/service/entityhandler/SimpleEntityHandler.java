package com.desoi.structra.service.entityhandler;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.jetbrains.annotations.Nullable;

public class SimpleEntityHandler extends GenericEntityHandler<Entity> {

    private final EntityType type;

    public SimpleEntityHandler(EntityType type) {
        this.type = type;
    }

    @Override
    protected @Nullable Entity spawnAndLoad0(Location location, ObjectNode node) {
        return location.getWorld().spawnEntity(location, type);
    }
}
