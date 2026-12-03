package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.model.Position;
import com.desoi.structra.model.StructraException;
import com.desoi.structra.service.Cache;
import com.desoi.structra.service.entityhandler.EntityOptions;
import com.desoi.structra.util.Util;
import com.desoi.structra.writer.StructureWriter;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@NotNullByDefault
public class WriteCommand implements SubCommand {

    @Override
    public String getName() {
        return "write";
    }

    @Override
    public @Nullable String getPermission() {
        return "structra.write";
    }

    @Override
    public int minArgs() {
        return 2;
    }

    @Override
    public String usage() {
        return "/structra write <fileName> [x y z world] [--batchSize <n>] [--skipDecorations] [--skipEntities]";
    }

    private static final List<String> FLAGS = List.of(CommandOptions.BATCH_SIZE, "--skipDecorations", "--skipEntities");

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
        List<String> args = parsed.args();
        Position position1 = Cache.getSelections(sender).getPosition1();
        Position position2 = Cache.getSelections(sender).getPosition2();
        if(position1 == null || position2 == null) {
            Util.tell(sender, "&cYou have missing positions.");
            return;
        }
        String fileName = args.get(1);
        File file = Util.structraFile(Structra.getInstance().getSavesFolder(), fileName);
        if(file == null) {
            Util.tell(sender, "&cInvalid file name '" + fileName + "'.");
            return;
        }
        if(file.exists()) {
            Util.tell(sender, "&cFile already exists, you can't overwrite it.");
            return;
        }

        //
        EntityOptions entityOptions = EntityOptions.from(parsed);
        Integer batchSize = CommandOptions.batchSize(sender, parsed);
        if(batchSize == null) return;
        Location originLocation = CommandOptions.origin(sender, parsed, this);
        if(originLocation == null) return;
        World world = Objects.requireNonNull(originLocation.getWorld());
        String selectionWorld = position1.getWorldName() != null ? position1.getWorldName() : position2.getWorldName();
        if(position1.getWorldName() != null && position2.getWorldName() != null && !position1.getWorldName().equals(position2.getWorldName())) {
            Util.tell(sender, String.format("&cYour positions are in different worlds ('%s' and '%s').", position1.getWorldName(), position2.getWorldName()));
            return;
        }
        if(selectionWorld != null && !selectionWorld.equals(world.getName())) {
            Util.tell(sender, String.format("&cYour selection is in world '%s', but the origin is in world '%s'.", selectionWorld, world.getName()));
            return;
        }
        StructureWriter structureWriter;
        try {
            structureWriter = new StructureWriter(file, sender, position1, position2, originLocation, 0, 20, batchSize, entityOptions, false);
        } catch (StructraException e) {
            Util.tellError(sender, e);
            return;
        }
        structureWriter.createWriteTask().execute();
        Util.tell(sender, "&aWriting Structure...");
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

        return CommandOptions.suggestPositional(before.size());
    }
}
