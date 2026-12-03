package com.desoi.structra.service.blockstate;

import com.desoi.structra.service.statehandler.IStateHandler;
import com.desoi.structra.service.statehandler.NonState;
import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.block.Shelf;
import org.jetbrains.annotations.NotNull;

/**
 * @since 1.1
 */
public class ShelfState implements IStateHandler<Shelf> {

    @Override
    public int minSupportedVersion() {
        return 12109;
    }

    @Override
    public void save(@NotNull Shelf blockState, @NotNull ObjectNode node) {
        saveTileState(blockState, node);
        NonState.saveInventory(blockState.getInventory(), JsonHelper.getOrCreate(node, "Inventory"));
    }

    @Override
    public void loadTo(@NotNull Shelf blockState, ObjectNode node) {
        loadToTileState(blockState, node);

        blockState.update(true, false);

        // Live object. Files written before 2.0-beta4 keep the items at the top level instead of under Inventory.
        ObjectNode inventoryNode = node.get("Inventory") instanceof ObjectNode wrapped ? wrapped : node;
        NonState.loadToInventory(blockState.getInventory(), inventoryNode);
    }
}
