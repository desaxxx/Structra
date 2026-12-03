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
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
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
        return "/structra paste <fileName> [batchSize] [x y z world] [--rotate <90|180|270>] [--skipHistory] [--skipDecorations] [--skipEntities]";
    }

    private static final List<String> FLAGS = List.of("--rotate", "--skipHistory", "--skipDecorations", "--skipEntities");
    private static final List<String> ROTATIONS = List.of("90", "180", "270", "LEFT", "RIGHT", "BACK");

    @Override
    public Set<String> valuedFlags() {
        return Set.of("--rotate");
    }

    @Override
    public Map<String, String> flagAliases() {
        return Map.of("-r", "--rotate");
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

        int batchSize = 50;
        int x, y, z;
        World world;
        if(sender instanceof Player player) {
            if(args.size() > 2) {
                batchSize = Util.parseInt(args.get(2), batchSize);
            }
            x = player.getLocation().getBlockX();
            y = player.getLocation().getBlockY();
            z = player.getLocation().getBlockZ();
            world = player.getWorld();
            if(args.size() > 6) {
                x = Util.parseInt(args.get(3), 0);
                y = Util.parseInt(args.get(4), 0);
                z = Util.parseInt(args.get(5), 0);
                world = Bukkit.getWorld(args.get(6));
            }
        }else {
            if(args.size() < 6) {
                Util.tell(sender, "&cUsage: /structra paste <fileName> <x> <y> <z> <world> [<batchSize>]");
                return;
            }
            x = Util.parseInt(args.get(2), 0);
            y = Util.parseInt(args.get(3), 0);
            z = Util.parseInt(args.get(4), 0);
            world = Bukkit.getWorld(args.get(5));
            if(args.size() > 6) {
                batchSize = Util.parseInt(args.get(6), batchSize);
            }
        }
        if(world == null) {
            Util.tell(sender, "&cWorld not found.");
            return;
        }
        Location originLocation = new Location(world, x, y, z);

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
        if (CommandArgs.isTypingFlag(current)) {
            return CommandArgs.startingWith(FLAGS.stream().filter(flag -> !before.has(flag)).toList(), current);
        }

        int length = before.size() + 1; // positional arguments including the one being typed
        if (length == 2) {
            return List.of("<fileName>");
        }
        if (sender instanceof Player) {
            if (length == 3) {
                return List.of("50","100","500","1000");
            } else if (length == 4) {
                return List.of("<x>");
            } else if (length == 5) {
                return List.of("<y>");
            } else if (length == 6) {
                return List.of("<z>");
            } else if (length == 7) {
                return List.of("<world>");
            }
        }else {
            if (length == 3) {
                return List.of("<x>");
            } else if (length == 4) {
                return List.of("<y>");
            } else if (length == 5) {
                return List.of("<z>");
            } else if (length == 6) {
                return List.of("<world>");
            } else if (length == 7) {
                return List.of("50","100","500","1000");
            }
        }

        return List.of();
    }
}
