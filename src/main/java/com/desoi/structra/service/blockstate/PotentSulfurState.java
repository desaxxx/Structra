package com.desoi.structra.service.blockstate;

import com.desoi.structra.service.statehandler.IStateHandler;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.block.PotentSulfur;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

public class PotentSulfurState implements IStateHandler<PotentSulfur> {

    @Override
    public int minSupportedVersion() {
        return 260200;
    }

    @Override
    public void save(@NonNull PotentSulfur blockState, @NotNull ObjectNode node) {
        saveTileState(blockState, node);
    }

    @Override
    public void loadTo(@NonNull PotentSulfur blockState, ObjectNode node) {
        loadToTileState(blockState, node);
    }
}
