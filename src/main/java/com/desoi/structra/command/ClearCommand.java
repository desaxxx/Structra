package com.desoi.structra.command;

import com.desoi.structra.loader.AirStructureFile;
import com.desoi.structra.loader.StructureClearTask;
import com.desoi.structra.loader.StructureLoader;
import com.desoi.structra.model.BlockTraversalOrder;
import com.desoi.structra.model.Position;
import com.desoi.structra.model.Rotation;
import com.desoi.structra.model.StructraException;
import com.desoi.structra.service.Cache;
import com.desoi.structra.service.entityhandler.EntityOptions;
import com.desoi.structra.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Clears the selected area to air in batches, saving its history first like a paste. */
@NotNullByDefault
public class ClearCommand implements SubCommand {

    @Override
    public String getName() {
        return "clear";
    }

    @Override
    public @Nullable String getPermission() {
        return "structra.clear";
    }

    @Override
    public String usage() {
        return "/structra clear [--batchSize <n>] [--skipHistory] [--skipDecorations] [--skipEntities]";
    }

    private static final List<String> FLAGS = List.of(CommandOptions.BATCH_SIZE, "--skipHistory", "--skipDecorations", "--skipEntities");

    @Override
    public Set<String> valuedFlags() {
        return Set.of(CommandOptions.BATCH_SIZE_KEY);
    }

    @Override
    public Map<String, String> flagAliases() {
        return Map.of(CommandOptions.BATCH_SIZE_ALIAS, CommandOptions.BATCH_SIZE_KEY);
    }

    @Override
    public void execute(CommandSender sender, CommandArgs parsed) {
        if (parsed.size() > 1) {
            tellUsage(sender);
            return;
        }
        Position position1 = Cache.getSelections(sender).getPosition1();
        Position position2 = Cache.getSelections(sender).getPosition2();
        if (position1 == null || position2 == null) {
            Util.tell(sender, "&cYou have missing positions.");
            return;
        }
        if (position1.getWorldName() != null && position2.getWorldName() != null && !position1.getWorldName().equals(position2.getWorldName())) {
            Util.tell(sender, String.format("&cYour positions are in different worlds ('%s' and '%s').", position1.getWorldName(), position2.getWorldName()));
            return;
        }
        World world = selectionWorld(sender, position1, position2);
        if (world == null) return;

        Integer batchSize = CommandOptions.batchSize(sender, parsed);
        if (batchSize == null) return;
        EntityOptions entityOptions = EntityOptions.from(parsed);
        boolean skipHistory = parsed.has("--skipHistory");

        StructureLoader structureLoader;
        StructureClearTask clearTask;
        try {
            AirStructureFile area = AirStructureFile.between(world, position1, position2);
            Location origin = Position.getMinimum(position1, position2).toLocation(world);
            structureLoader = new StructureLoader(area, sender, 0, 20, batchSize, origin, BlockTraversalOrder.DEFAULT, Rotation.NONE, entityOptions);
            clearTask = structureLoader.createClearTask();
        } catch (StructraException e) {
            Util.tellError(sender, e);
            return;
        }

        if (skipHistory) {
            clearTask.execute();
        } else {
            structureLoader.saveHistory(clearTask::execute);
        }
        Util.tell(sender, "&aClearing area...");
    }

    /** The world of the selection; a player's own world if the positions name none. Null if not found (the sender was told). */
    private static @Nullable World selectionWorld(CommandSender sender, Position position1, Position position2) {
        String worldName = position1.getWorldName() != null ? position1.getWorldName() : position2.getWorldName();
        if (worldName == null) {
            if (sender instanceof Player player) return player.getWorld();
            Util.tell(sender, "&cYour selection has no world.");
            return null;
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) Util.tell(sender, "&cWorld not found.");
        return world;
    }

    @Override
    public Collection<String> suggest(CommandSender sender, String[] args) {
        String current = args[args.length - 1];
        CommandArgs before = CommandArgs.beforeLast(args, valuedFlags(), flagAliases());
        if (before.missingValues().contains(CommandOptions.BATCH_SIZE_KEY)) {
            return CommandArgs.startingWith(CommandOptions.BATCH_SIZE_SUGGESTIONS, current);
        }
        if (CommandArgs.isTypingFlag(current)) {
            return CommandArgs.startingWith(FLAGS.stream().filter(flag -> !before.has(flag)).toList(), current);
        }
        return List.of();
    }
}
