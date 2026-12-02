package com.desoi.structra.service.blockstate;

import com.desoi.structra.service.statehandler.IStateHandler;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.block.PotentSulfur;
import org.jetbrains.annotations.NotNull;

public class PotentSulfurState implements IStateHandler<PotentSulfur> {

    @Override
    public int minSupportedVersion() {
        return 260200;
    }

    @Override
    public void save(@NotNull PotentSulfur blockState, @NotNull ObjectNode node) {
        saveTileState(blockState, node);
    }

    @Override
    public void loadTo(@NotNull PotentSulfur blockState, ObjectNode node) {
        loadToTileState(blockState, node);
    }
}
