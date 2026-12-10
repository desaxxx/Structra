package com.desoi.structra.util;

import com.desoi.structra.Structra;
import com.desoi.structra.model.Position;
import com.desoi.structra.model.StructraException;
import com.desoi.structra.service.Cache;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class Util {

    public static final String PREFIX = "[Structra] ";

    public static void log(String... msg) {
        for (String s : msg) {
            Bukkit.getConsoleSender().sendMessage(HexUtil.parse(PREFIX + s));
        }
    }

    public static void tell(@NotNull CommandSender receiver, @NotNull String... msg) {
        for (String s : msg) {
            receiver.sendMessage(HexUtil.parse(PREFIX + s));
        }
    }



    public static void tellError(@NotNull CommandSender receiver, @NotNull StructraException exception) {
        String message = String.valueOf(exception.getMessage());
        if(message.startsWith(PREFIX)) message = message.substring(PREFIX.length());
        tell(receiver, "&c" + message);
    }


    private static final boolean DEBUG = true;
    public static void debug(String... msg) {
        if (DEBUG) {
            for (String s : msg) {
                log("[Debug] " + s);
            }
        }
    }


    public static void selectPosition(@NotNull CommandSender sender, @NotNull Position position, int pos) {
        if(!(pos == 1 || pos == 2)) return;

        if(pos == 1) {
            Cache.getSelections(sender).setPosition1(position);
        }else {
            Cache.getSelections(sender).setPosition2(position);
        }
        Util.tell(sender,"&aSet POSITION " + pos + " to location [" + position.getX() + "," + position.getY() + "," + position.getZ() + "]");
    }


    public static int parseInt(@NotNull String str, int def) {
        try {
            return Integer.parseInt(str);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    @NotNull
    public static List<String> savesFileNames() {
        try {
            File[] saveFiles = Structra.getInstance().getSavesFolder().listFiles(l -> l.getName().endsWith(Structra.FILE_EXTENSION));
            if(saveFiles == null) return new ArrayList<>();
            return Arrays.stream(saveFiles).map(f -> f.getName().substring(0, f.getName().length() - Structra.FILE_EXTENSION.length())).toList();
        } catch (SecurityException e) {
            return new ArrayList<>();
        }
    }

    /**
     * The history names, newest first. A name holds the time of its paste ({@code history_yyyy-MM-dd_HH-mm-ss}, with
     * {@code -SSS} since 2.0-beta4), so the reverse name order is the reverse paste order. The file's modification
     * time is not used: undoing a history rewrites its file.
     */
    @NotNull
    public static List<String> historyFileNames() {
        File[] historyFiles = Structra.getInstance().getHistoryFolder().listFiles(l -> l.getName().endsWith(Structra.FILE_EXTENSION));
        if (historyFiles == null) return new ArrayList<>();
        return Arrays.stream(historyFiles)
                .map(f -> f.getName().substring(0, f.getName().length() - Structra.FILE_EXTENSION.length()))
                .sorted(Comparator.reverseOrder())
                .toList();
    }

    /** Whether a class is present on this server, e.g. API added after the oldest supported version. */
    public static boolean classExists(@NotNull String className) {
        try {
            Class.forName(className, false, Util.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /**
     * The Structra file named {@code name} directly inside {@code folder}, or null when the name would leave the folder
     * (a path separator, or a name the file system resolves elsewhere) or is empty.
     */
    public static @Nullable File structraFile(@NotNull File folder, @NotNull String name) {
        if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.indexOf('\0') >= 0) return null;
        File file = new File(folder, name + Structra.FILE_EXTENSION);
        try {
            if (!file.getCanonicalFile().getParentFile().equals(folder.getCanonicalFile())) return null;
        } catch (IOException e) {
            return null;
        }
        return file;
    }
}
