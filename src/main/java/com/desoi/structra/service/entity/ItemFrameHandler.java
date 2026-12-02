package com.desoi.structra.service.entity;

import com.desoi.structra.model.Position;
import com.desoi.structra.service.entityhandler.GenericEntityHandler;
import com.desoi.structra.service.entityhandler.NonEntity;
import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.NumericNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.bukkit.Location;
import org.bukkit.Rotation;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemFrame;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class ItemFrameHandler extends GenericEntityHandler<ItemFrame> {

    private final EntityType type;

    public ItemFrameHandler(EntityType type) {
        this.type = type;
    }

    @Override
    public void save(@NotNull ItemFrame entity, @NotNull ObjectNode node) {
        super.save(entity, node);

        if (!entity.getItem().getType().isAir()) {
            node.put("Item", JsonHelper.serializeItemStack(entity.getItem()));
        }
        node.put("ItemDropChance", entity.getItemDropChance());
        node.put("Rotation", entity.getRotation().name());
        node.put("Visible", entity.isVisible());
        node.put("Fixed", entity.isFixed());

        NonEntity.saveHanging(entity, node);
    }

    @Override
    public @NotNull List<Position> blockDependencies(@NotNull ObjectNode node) {
        return NonEntity.hangingDependencies(node);
    }

    @Override
    protected @Nullable Entity spawnAndLoad0(Location location, ObjectNode node) {
        ItemFrame itemFrame = (ItemFrame) location.getWorld().spawnEntity(location, type);

        if (node.get("Item") instanceof TextNode itemNode) {
            itemFrame.setItem(JsonHelper.deserializeItemStack(itemNode));
        }
        if (node.get("ItemDropChance") instanceof NumericNode itemDropChangeNode) {
            itemFrame.setItemDropChance(itemDropChangeNode.floatValue());
        }
        if (node.get("Rotation") instanceof TextNode rotationNode) {
            try {
                itemFrame.setRotation(Rotation.valueOf(rotationNode.asText()));
            } catch (IllegalArgumentException ignored) {}
        }
        if (node.get("Visible") instanceof BooleanNode visibleNode) {
            itemFrame.setVisible(visibleNode.asBoolean());
        }
        if (node.get("Fixed") instanceof BooleanNode fixedNode) {
            itemFrame.setFixed(fixedNode.asBoolean());
        }

        NonEntity.loadHanging(itemFrame, node);

        return itemFrame;
    }
}
