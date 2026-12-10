package com.desoi.structra.loader;

import com.desoi.structra.model.Position;
import com.desoi.structra.util.Validate;
import com.desoi.structra.writer.StructureWriter;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;

import java.io.File;

/**
 * A structure of air the size of an area, kept in memory: what {@link StructureClearTask} places. Its relative is
 * zero, so loading it with the area's minimum corner as the origin covers exactly the area.
 * <p>
 * Every block is air, so the file holds no blocks: its palette and block list stay empty, and only its size counts.
 * {@link StructureLoader} skips the block list for it, and it can be cleared but not pasted.
 *
 * @since 2.0-beta5
 */
public class AirStructureFile extends StructureFile {

    /** @param name what the clear is listed as, e.g. by {@code /structra terminate}; no file is read or written */
    public AirStructureFile(@NotNull String name, int xSize, int ySize, int zSize) {
        super(new File(name), root(xSize, ySize, zSize));
    }

    /** The air structure covering the area between two corners, named after the world and the corners. */
    public static @NotNull AirStructureFile between(@NotNull World world, @NotNull Position pos1, @NotNull Position pos2) {
        Validate.notNull(world, "World cannot be null.");
        Validate.notNull(pos1, pos2, "Positions cannot be null.");
        Position min = Position.getMinimum(pos1, pos2);
        Position max = Position.getMaximum(pos1, pos2);
        String name = String.format("%s (%d,%d,%d)-(%d,%d,%d)", world.getName(),
                min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ());
        return new AirStructureFile(name, max.width(min), max.height(min), max.length(min));
    }

    private static ObjectNode root(int xSize, int ySize, int zSize) {
        Validate.validate(xSize > 0 && ySize > 0 && zSize > 0, "Area size must be positive.");
        long volume = (long) xSize * ySize * zSize;
        Validate.validate(volume <= Integer.MAX_VALUE, "Area is too large.");

        JsonNodeFactory factory = JsonNodeFactory.instance;
        ObjectNode root = factory.objectNode();
        root.put("Version", StructureWriter.WRITER_VERSION);
        ObjectNode size = root.putObject("Size");
        size.put("x", xSize);
        size.put("y", ySize);
        size.put("z", zSize);
        ObjectNode relative = root.putObject("Relative");
        relative.put("x", 0);
        relative.put("y", 0);
        relative.put("z", 0);
        root.putObject("Palette");
        root.putArray("BlockData");
        root.putObject("TileEntities");
        root.putObject("Entities");
        return root;
    }
}
