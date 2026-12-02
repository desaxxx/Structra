package com.desoi.structra.service.entityhandler;

import com.desoi.structra.model.Position;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Hanging;
import org.jetbrains.annotations.NotNullByDefault;

import java.util.List;

@NotNullByDefault
public class NonEntity {

    public static <E extends Hanging> void saveHanging(E hanging, ObjectNode node) {
        node.put("AttachedFace", hanging.getAttachedFace().name());
    }

    public static List<Position> hangingDependencies(ObjectNode node) {
        if (!(node.get("AttachedFace") instanceof TextNode attachedFaceNode)) return List.of();
        try {
            BlockFace face = BlockFace.valueOf(attachedFaceNode.asText());
            return List.of(new Position(face.getModX(), face.getModY(), face.getModZ()));
        } catch (IllegalArgumentException e) {
            return List.of();
        }
    }

    public static <E extends Hanging> void loadHanging(E hanging, ObjectNode node) {
        if (node.get("AttachedFace") instanceof TextNode attachedFaceNode) {
            try {
                hanging.setFacingDirection(BlockFace.valueOf(attachedFaceNode.asText()).getOppositeFace(), true);
            } catch (IllegalArgumentException ignored) {}
        }
    }
}
