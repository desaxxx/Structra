package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.history.HistoryFile;
import com.desoi.structra.history.HistoryLocks;
import com.desoi.structra.loader.StructureLoader;
import com.desoi.structra.loader.StructurePasteTask;
import com.desoi.structra.model.BlockTraversalOrder;
import com.desoi.structra.model.StructraException;
import com.desoi.structra.util.Util;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

@NotNullByDefault
public class PasteHistoryCommand implements SubCommand {

    @Override
    public String getName() {
        return "pasteHistory";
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
        return "/structra pasteHistory <fileName> [--batchSize <n>]";
    }

    @Override
    public Set<String> valuedFlags() {
        return Set.of(CommandOptions.BATCH_SIZE_KEY);
    }

    @Override
    public Map<String, String> flagAliases() {
        return Map.of(CommandOptions.BATCH_SIZE_ALIAS, CommandOptions.BATCH_SIZE_KEY);
    }

    @Override
    public void execute(CommandSender sender, CommandArgs args) {
        if(args.size() != 2) {
            tellUsage(sender);
            return;
        }
        Integer batchSize = CommandOptions.batchSize(sender, args);
        if(batchSize == null) return;

        String fileName = args.args().get(1);
        File file = Util.structraFile(Structra.getInstance().getHistoryFolder(), fileName);
        if(file == null) {
            Util.tell(sender, "&cInvalid file name '" + fileName + "'.");
            return;
        }
        if(!file.exists()) {
            Util.tell(sender, "&cFile doesn't exist.");
            return;
        }

        if(HistoryLocks.isLocked(fileName)) {
            Util.tell(sender, "&cHistory '" + fileName + "' is still being pasted or undone.");
            return;
        }

        try {
            HistoryFile historyFile = new HistoryFile(file);
            StructureLoader structureLoader = new StructureLoader(historyFile, sender, 0, 20, batchSize, BlockTraversalOrder.DEFAULT);
            StructurePasteTask pasteTask = structureLoader.createPasteTask();
            pasteTask.execute();
            if (!pasteTask.isRunning()) return; // refused, and the sender was told why
        } catch (StructraException e) {
            Util.tellError(sender, e);
            return;
        }

        Util.tell(sender, "&aLoading History Structure...");
    }

    @Override
    public Collection<String> suggest(CommandSender sender, String[] args) {
        String current = args[args.length - 1];
        CommandArgs before = CommandArgs.beforeLast(args, valuedFlags(), flagAliases());
        if (before.missingValues().contains(CommandOptions.BATCH_SIZE_KEY)) {
            return CommandArgs.startingWith(CommandOptions.BATCH_SIZE_SUGGESTIONS, current);
        }
        if (CommandArgs.isTypingFlag(current)) {
            return before.has(CommandOptions.BATCH_SIZE_KEY) ? List.of() : CommandArgs.startingWith(List.of(CommandOptions.BATCH_SIZE), current);
        }
        if (before.size() == 1) {
            return Util.historyFileNames();
        }

        return List.of();
    }
}
