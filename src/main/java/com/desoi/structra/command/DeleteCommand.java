package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.util.Util;
import com.desoi.structra.util.Validate;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.Collection;
import java.util.List;

@NotNullByDefault
public class DeleteCommand implements SubCommand {

    @Override
    public String getName() {
        return "delete";
    }

    @Override
    public @Nullable String getPermission() {
        return "structra.delete";
    }

    @Override
    public int minArgs() {
        return 2;
    }

    @Override
    public String usage() {
        return "/structra delete <fileName>";
    }

    @Override
    public void execute(CommandSender sender, CommandArgs args) {
        String fileName = args.args().get(1);
        File file = Util.structraFile(Structra.getInstance().getSavesFolder(), fileName);
        if(file == null) {
            Util.tell(sender, "&cInvalid file name '" + fileName + "'.");
            return;
        }
        if(!file.exists()) {
            Util.tell(sender, "&cFile doesn't exist.");
            return;
        }

        boolean result = Validate.validateException(file::delete, "Failed to delete file.", true);
        if(result) {
            Util.tell(sender, "&aFile was deleted successfully!");
        }
    }

    @Override
    public Collection<String> suggest(CommandSender sender, String[] args) {
        if (args.length == 2) {
            return Util.savesFileNames();
        }

        return List.of();
    }
}
