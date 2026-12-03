package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.loader.StructureFile;
import com.desoi.structra.loader.StructureLoader;
import com.desoi.structra.loader.StructurePasteTask;
import com.desoi.structra.model.BlockTraversalOrder;
import com.desoi.structra.model.Rotation;
import com.desoi.structra.model.StructraException;
import com.desoi.structra.service.entityhandler.EntityOptions;
import com.desoi.structra.util.Util;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@NotNullByDefault
public class PasteCommand implements SubCommand {

    @Override
    public String getName() {
        return "paste";
    }

    @Override
    public @Nullable String getPermission() {
        return "structra.paste";
    }

    @Override
    public int minArgs() {
        return 2;
    }

    @Override
    public String usage() {
        return "/structra paste <fileName> [x y z world] [--batchSize <n>] [--rotate <90|180|270>] [--skipHistory] [--skipDecorations] [--skipEntities]";
    }

    private static final List<String> FLAGS = List.of(CommandOptions.BATCH_SIZE, "--rotate", "--skipHistory", "--skipDecorations", "--skipEntities");
    private static final List<String> ROTATIONS = List.of("90", "180", "270", "LEFT", "RIGHT", "BACK");

    @Override
    public Set<String> valuedFlags() {
        return Set.of("--rotate", CommandOptions.BATCH_SIZE_KEY);
    }

    @Override
    public Map<String, String> flagAliases() {
        return Map.of("-r", "--rotate", CommandOptions.BATCH_SIZE_ALIAS, CommandOptions.BATCH_SIZE_KEY);
    }

    @Override
    public void execute(CommandSender sender, CommandArgs parsed) {
        List<String> args = parsed.args();
        String fileName = args.get(1);
        File file = Util.structraFile(Structra.getInstance().getSavesFolder(), fileName);
        if(file == null) {
            Util.tell(sender, "&cInvalid file name '" + fileName + "'.");
            return;
        }
        if(!file.exists()) {
            Util.tell(sender, "&cFile doesn't exist.");
            return;
        }

        EntityOptions entityOptions = EntityOptions.from(parsed);
        boolean skipHistory = parsed.has("--skipHistory");
        Rotation rotation = Rotation.NONE;
        String rotateValue = parsed.value("--rotate");
        if(rotateValue != null) {
            Rotation matched = matchRotation(rotateValue);
            if(matched == null) {
                Util.tell(sender, "&cInvalid rotation '" + rotateValue + "'. Use 90, 180 or 270.");
                return;
            }
            rotation = matched;
        }

        Integer batchSize = CommandOptions.batchSize(sender, parsed);
        if(batchSize == null) return;
        Location originLocation = CommandOptions.origin(sender, parsed, this);
        if(originLocation == null) return;

        BlockTraversalOrder traversalOrder = BlockTraversalOrder.DEFAULT;
        StructureLoader structureLoader;
        StructurePasteTask pasteTask;
        try {
            StructureFile structureFile = new StructureFile(file);
            structureLoader = new StructureLoader(structureFile, sender, 0, 20, batchSize, originLocation, traversalOrder, rotation, entityOptions);
            pasteTask = structureLoader.createPasteTask();
        } catch (StructraException e) {
            Util.tellError(sender, e);
            return;
        }

        if(skipHistory) {
            pasteTask.execute();
        }else {
            structureLoader.saveHistory(pasteTask::execute);
        }
        Util.tell(sender, "&aLoading Structure...");
    }

    private @Nullable Rotation matchRotation(String value) {
        return switch (value.toUpperCase(Locale.ROOT)) {
            case "0", "NONE" -> Rotation.NONE;
            case "90", "CW_90", "RIGHT" -> Rotation.CW_90;
            case "180", "CW_180", "BACK" -> Rotation.CW_180;
            case "270", "CW_270", "LEFT" -> Rotation.CW_270;
            default -> null;
        };
    }

    @Override
    public Collection<String> suggest(CommandSender sender, String[] args) {
        String current = args[args.length - 1];
        CommandArgs before = CommandArgs.beforeLast(args, valuedFlags(), flagAliases());
        if (before.missingValues().contains("--rotate")) {
            return CommandArgs.startingWith(ROTATIONS, current);
        }
        if (before.missingValues().contains(CommandOptions.BATCH_SIZE_KEY)) {
            return CommandArgs.startingWith(CommandOptions.BATCH_SIZE_SUGGESTIONS, current);
        }
        if (CommandArgs.isTypingFlag(current)) {
            return CommandArgs.startingWith(FLAGS.stream().filter(flag -> !before.has(flag)).toList(), current);
        }
        if (before.size() == 1) {
            return CommandArgs.startingWith(Util.savesFileNames(), current);
        }

        return CommandOptions.suggestPositional(before.size());
    }
}
