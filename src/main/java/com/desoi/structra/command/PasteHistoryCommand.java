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
        return "/structra pasteHistory <fileName> [batchSize]";
    }

    @Override
    public void execute(CommandSender sender, CommandArgs args) {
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

        int batchSize = 50;
        if(args.size() > 2) {
            batchSize = Util.parseInt(args.args().get(2), batchSize);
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
        if (args.length == 2) {
            return Util.historyFileNames();
        } else if (args.length == 3) {
            return List.of("50", "100", "500", "1000");
        }

        return List.of();
    }
}
