package com.desoi.structra.loader;

import com.desoi.structra.Structra;
import com.desoi.structra.model.Position;
import com.desoi.structra.util.JsonHelper;
import com.desoi.structra.util.Validate;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import org.jetbrains.annotations.NotNull;

import java.io.File;

public class StructureFile {
    protected final @NotNull File file;
    protected final @NotNull ObjectNode root;

    protected final @NotNull String version;
    protected final int xSize;
    protected final int ySize;
    protected final int zSize;
    protected final @NotNull Position relative;
    protected final boolean legacyLayout;

    protected final @NotNull ObjectNode paletteNode;
    protected final @NotNull ArrayNode blockDataNode;
    protected final @NotNull ObjectNode tileEntitiesNode;
    protected final @NotNull ObjectNode entitiesNode;

    public StructureFile(File file) {
        this(file, readRoot(file));
    }

    /**
     * A structure whose content is already in memory; {@code file} is not read and need not exist.
     *
     * @since 2.0-beta5
     */
    protected StructureFile(File file, ObjectNode root) {
        Validate.notNull(file, "File cannot be null.");
        Validate.notNull(root, "Root node cannot be null.");
        this.root = root;
        Validate.validate(root.get("Version") instanceof TextNode, "Failed to read Version node - expected a text.");
        Validate.validate(root.get("Size") instanceof ObjectNode sizeNode &&
                sizeNode.get("x") instanceof IntNode &&
                sizeNode.get("y") instanceof IntNode &&
                sizeNode.get("z") instanceof IntNode, "Failed to read Size node - expected (x:int, y:int, z:int).");
        Validate.validate(root.get("Relative") instanceof ObjectNode relativeNode &&
                relativeNode.get("x") instanceof IntNode &&
                relativeNode.get("y") instanceof IntNode &&
                relativeNode.get("z") instanceof IntNode, "Failed to read Relative node - expected (x:int, y:int, z:int).");
        Validate.validate(root.get("Palette") instanceof ObjectNode, "Failed to read Palette node - expected an object.");
        Validate.validate(root.get("BlockData") instanceof ArrayNode, "Failed to read BlockData node - expected an array.");
        Validate.validate(root.get("TileEntities") instanceof ObjectNode, "Failed to read TileEntities node - expected an object.");

        this.file = file;
        this.version = root.get("Version").asText();
        ObjectNode sizeNode = (ObjectNode) root.get("Size");
        int fileX = sizeNode.get("x").asInt();
        int fileY = sizeNode.get("y").asInt();
        int fileZ = sizeNode.get("z").asInt();
        ArrayNode blockData = (ArrayNode) root.get("BlockData");
        this.legacyLayout = isLegacyLayout(blockData.size(), fileX, fileY, fileZ);
        if (legacyLayout && isHistoryFile()) {
            // the beta2 paste also changed the extra layer, so undo restores it too
            fileX++;
            fileY++;
            fileZ++;
        } else if (legacyLayout) {
            blockData = trimLegacyLayer(blockData, fileX, fileY, fileZ);
        }
        this.xSize = fileX;
        this.ySize = fileY;
        this.zSize = fileZ;
        ObjectNode relativeNode = (ObjectNode) root.get("Relative");
        this.relative = new Position(relativeNode.get("x").asInt(), relativeNode.get("y").asInt(), relativeNode.get("z").asInt());
        this.paletteNode = (ObjectNode) root.get("Palette");
        this.blockDataNode = blockData;
        this.tileEntitiesNode = (ObjectNode) root.get("TileEntities");
        JsonNode entitiesRaw = root.get("Entities");
        this.entitiesNode = entitiesRaw instanceof ObjectNode ? (ObjectNode) entitiesRaw : JsonNodeFactory.instance.objectNode();
    }

    private static ObjectNode readRoot(File file) {
        Validate.notNull(file, "File cannot be null.");
        Validate.validate(file.exists(), "File doesn't exist.");
        Validate.validate(file.getName().endsWith(Structra.FILE_EXTENSION), String.format("File extension must be '%s'.", Structra.FILE_EXTENSION));
        return Validate.validateException(() -> (ObjectNode) JsonHelper.OBJECT_MAPPER.readTree(file), "Failed to read root node of the file.", true);
    }

    /**
     * Files written by 2.0-beta2 hold one extra layer of blocks past the maximum corner on every axis (its traversal
     * walked {@code size + 1} blocks per axis), while their {@code Size} is the selection's.
     *
     * @since 2.0-beta3
     */
    static boolean isLegacyLayout(int blockCount, int xSize, int ySize, int zSize) {
        if (xSize <= 0 || ySize <= 0 || zSize <= 0) return false;
        return blockCount == (long) (xSize + 1) * (ySize + 1) * (zSize + 1);
    }

    /**
     * Drops the extra layer of a 2.0-beta2 block list, keeping the selection in the current order (x, then y, then z).
     *
     * @since 2.0-beta3
     */
    static @NotNull ArrayNode trimLegacyLayer(@NotNull ArrayNode legacy, int xSize, int ySize, int zSize) {
        ArrayNode trimmed = JsonNodeFactory.instance.arrayNode(xSize * ySize * zSize);
        for (int z = 0; z < zSize; z++) {
            for (int y = 0; y < ySize; y++) {
                for (int x = 0; x < xSize; x++) {
                    trimmed.add(legacy.get(x + y * (xSize + 1) + z * (xSize + 1) * (ySize + 1)));
                }
            }
        }
        return trimmed;
    }

    public boolean isHistoryFile() {
        return false;
    }

    /**
     * @return whether the file was written by 2.0-beta2 (see {@link #isLegacyLayout(int, int, int, int)})
     * @since 2.0-beta3
     */
    public boolean isLegacyLayout() {
        return legacyLayout;
    }

    public @NotNull File getFile() {
        return file;
    }

    public @NotNull ObjectNode getRoot() {
        return root;
    }

    public @NotNull String getVersion() {
        return version;
    }

    public int getXSize() {
        return xSize;
    }

    public int getYSize() {
        return ySize;
    }

    public int getZSize() {
        return zSize;
    }

    public @NotNull Position getRelative() {
        return relative;
    }

    public @NotNull ObjectNode getPaletteNode() {
        return paletteNode;
    }

    public @NotNull ArrayNode getBlockDataNode() {
        return blockDataNode;
    }

    public @NotNull ObjectNode getTileEntitiesNode() {
        return tileEntitiesNode;
    }

    public @NotNull ObjectNode getEntitiesNode() {
        return entitiesNode;
    }
}
