package com.desoi.structra.command;

import com.desoi.structra.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The {@code --batchSize} flag (write, paste, pasteHistory and clear) and the {@code [x y z world]} origin (write and paste). */
@NotNullByDefault
final class CommandOptions {

    static final String BATCH_SIZE = "--batchSize";
    /** Key of {@link #BATCH_SIZE} in {@link CommandArgs} (flags are matched lower-case). */
    static final String BATCH_SIZE_KEY = "--batchsize";
    static final String BATCH_SIZE_ALIAS = "-b";
    static final int DEFAULT_BATCH_SIZE = 500;
    static final List<String> BATCH_SIZE_SUGGESTIONS = List.of("50", "100", "500", "1000");

    private CommandOptions() {
    }

    /**
     * @return the {@code --batchSize} value, {@link #DEFAULT_BATCH_SIZE} without the flag, or null when the value is
     *         not a positive whole number (the sender was told)
     */
    static @Nullable Integer batchSize(CommandSender sender, CommandArgs args) {
        String value = args.value(BATCH_SIZE_KEY);
        if (value == null) return DEFAULT_BATCH_SIZE;
        try {
            int batchSize = Integer.parseInt(value);
            if (batchSize > 0) return batchSize;
        } catch (NumberFormatException ignored) {
        }
        Util.tell(sender, "&cInvalid batch size '" + value + "'. Use a positive whole number.");
        return null;
    }

    /**
     * Reads the origin after the file name: nothing (a player's own block location) or exactly {@code x y z world}.
     *
     * @return the origin, or null when the arguments don't fit (the sender was told)
     */
    static @Nullable Location origin(CommandSender sender, CommandArgs args, SubCommand command) {
        int extra = args.size() - 2;
        if (extra == 0 && sender instanceof Player player) {
            Location location = player.getLocation();
            return new Location(player.getWorld(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
        }
        if (extra == 0) {
            Util.tell(sender, "&cThe console has to give the origin: x y z world.");
            command.tellUsage(sender);
            return null;
        }
        if (extra != 4) {
            command.tellUsage(sender);
            return null;
        }

        Integer x = parseInt(args.arg(2));
        Integer y = parseInt(args.arg(3));
        Integer z = parseInt(args.arg(4));
        if (x == null || y == null || z == null) {
            Util.tell(sender, String.format("&cInvalid coordinates '%s %s %s'.", args.arg(2), args.arg(3), args.arg(4)));
            command.tellUsage(sender);
            return null;
        }
        World world = Bukkit.getWorld(args.arg(5, ""));
        if (world == null) {
            Util.tell(sender, "&cWorld not found.");
            return null;
        }
        return new Location(world, x, y, z);
    }

    /** Placeholders for {@code <fileName> [x y z world]}, given the positional arguments before the one being typed. */
    static List<String> suggestPositional(int positionalBefore) {
        return switch (positionalBefore + 1) {
            case 2 -> List.of("<fileName>");
            case 3 -> List.of("<x>");
            case 4 -> List.of("<y>");
            case 5 -> List.of("<z>");
            case 6 -> List.of("<world>");
            default -> List.of();
        };
    }

    private static @Nullable Integer parseInt(@Nullable String value) {
        if (value == null) return null;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
