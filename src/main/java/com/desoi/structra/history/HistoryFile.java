package com.desoi.structra.history;

import com.desoi.structra.loader.StructureFile;
import com.desoi.structra.util.JsonHelper;
import com.desoi.structra.util.Validate;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.List;
import java.util.UUID;

public class HistoryFile extends StructureFile {

    public static final NamespacedKey HISTORY_TAG = new NamespacedKey("structra", "history");

    protected final @NotNull Location originLocation;
    protected final @NotNull World originWorld;
    private final @Nullable ArrayNode spawnedEntities;

    public HistoryFile(File file) {
        super(file);
        Validate.validate(root.get("Origin") instanceof ObjectNode originNode &&
                originNode.get("x") instanceof IntNode &&
                originNode.get("y") instanceof IntNode &&
                originNode.get("z") instanceof IntNode &&
                originNode.get("world") instanceof TextNode, "Failed to read Origin node - expected (x:int, y:int, z:int, world:string).");

        ObjectNode originNode = (ObjectNode) root.get("Origin");
        this.originWorld = Validate.validateException(() -> Bukkit.getWorld(originNode.get("world").asText()), "World not found.");
        this.originLocation = new Location(originWorld, originNode.get("x").asInt(), originNode.get("y").asInt(), originNode.get("z").asInt());

        JsonNode spawnedEntitiesNode = root.get("SpawnedEntities");
        if (spawnedEntitiesNode instanceof ArrayNode) {
            this.spawnedEntities = (ArrayNode) spawnedEntitiesNode;
        } else {
            this.spawnedEntities = null;
        }
    }

    @Override
    public boolean isHistoryFile() {
        return true;
    }

    public @NotNull Location getOriginLocation() {
        return originLocation;
    }

    public @NotNull World getOriginWorld() {
        return originWorld;
    }

    public @Nullable ArrayNode getSpawnedEntities() {
        return spawnedEntities;
    }
}
