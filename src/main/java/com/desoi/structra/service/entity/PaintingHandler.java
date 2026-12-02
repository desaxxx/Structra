package com.desoi.structra.service.entity;

import com.desoi.structra.model.Position;
import com.desoi.structra.service.entityhandler.GenericEntityHandler;
import com.desoi.structra.service.entityhandler.NonEntity;
import com.fasterxml.jackson.databind.node.NumericNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.bukkit.Art;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Painting;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class PaintingHandler extends GenericEntityHandler<Painting> {

    @Override
    public void save(@NotNull Painting entity, @NotNull ObjectNode node) {
        super.save(entity, node);

        Art art = entity.getArt();
        node.put("Art", ((Keyed) art).getKey().toString());
        node.put("Width", artSize(art, "getBlockWidth"));
        node.put("Height", artSize(art, "getBlockHeight"));

        NonEntity.saveHanging(entity, node);
    }

    @Override
    public @NotNull List<Position> blockDependencies(@NotNull ObjectNode node) {
        BlockFace attachedFace = attachedFace(node);
        if (attachedFace == null) return List.of();
        boolean alongX = attachedFace == BlockFace.NORTH || attachedFace == BlockFace.SOUTH;
        boolean alongZ = attachedFace == BlockFace.EAST || attachedFace == BlockFace.WEST;
        if (!alongX && !alongZ) return NonEntity.hangingDependencies(node);

        int width = size(node, "Width");
        int height = size(node, "Height");
        List<Position> dependencies = new ArrayList<>();
        for (int h = -(width / 2); h <= (width - 1) / 2; h++) {
            for (int v = -(height / 2); v <= (height - 1) / 2; v++) {
                dependencies.add(new Position(
                        attachedFace.getModX() + (alongX ? h : 0),
                        attachedFace.getModY() + v,
                        attachedFace.getModZ() + (alongZ ? h : 0)));
            }
        }
        return dependencies;
    }

    @Override
    protected @Nullable Entity spawnAndLoad0(Location location, ObjectNode node) {
        Location spawnLocation = location.clone();
        BlockFace attachedFace = attachedFace(node);
        BlockFace along = attachedFace == null ? null : counterClockwise(attachedFace.getOppositeFace());
        if (along != null && size(node, "Width") % 2 == 0) {
            spawnLocation.subtract(along.getModX() * 0.5, 0, along.getModZ() * 0.5);
        }
        if (size(node, "Height") % 2 == 0) {
            spawnLocation.subtract(0, 0.5, 0);
        }

        Painting painting = (Painting) location.getWorld().spawnEntity(spawnLocation, EntityType.PAINTING);

        NonEntity.loadHanging(painting, node);

        if (node.get("Art") instanceof TextNode artNode) {
            NamespacedKey key = NamespacedKey.fromString(artNode.asText());
            Art art = key == null ? null : Registry.ART.get(key);
            if (art != null) painting.setArt(art, true);
        }

        return painting;
    }

    private static @Nullable BlockFace attachedFace(ObjectNode node) {
        if (!(node.get("AttachedFace") instanceof TextNode faceNode)) return null;
        try {
            return BlockFace.valueOf(faceNode.asText());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static int size(ObjectNode node, String field) {
        return node.get(field) instanceof NumericNode sizeNode ? Math.max(1, sizeNode.intValue()) : 1;
    }

    private static @Nullable BlockFace counterClockwise(BlockFace facing) {
        return switch (facing) {
            case NORTH -> BlockFace.WEST;
            case WEST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.EAST;
            case EAST -> BlockFace.NORTH;
            default -> null;
        };
    }

    private static int artSize(Art art, String method) {
        try {
            return ((Number) Art.class.getMethod(method).invoke(art)).intValue();
        } catch (ReflectiveOperationException | ClassCastException e) {
            return 1;
        }
    }
}
