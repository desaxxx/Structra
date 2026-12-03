package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.model.Position;
import com.desoi.structra.model.StructraException;
import com.desoi.structra.service.Cache;
import com.desoi.structra.service.entityhandler.EntityOptions;
import com.desoi.structra.util.Util;
import com.desoi.structra.writer.StructureWriter;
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
        return "/structra write <fileName> [batchSize] [x y z world] [--skipDecorations] [--skipEntities]";
    }

    private static final List<String> FLAGS = List.of("--skipDecorations", "--skipEntities");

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
                Util.tell(sender, "&cUsage: /structra write <fileName> <x> <y> <z> <world> [<batchSize>]");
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
        String selectionWorld = position1.getWorldName() != null ? position1.getWorldName() : position2.getWorldName();
        if(position1.getWorldName() != null && position2.getWorldName() != null && !position1.getWorldName().equals(position2.getWorldName())) {
            Util.tell(sender, String.format("&cYour positions are in different worlds ('%s' and '%s').", position1.getWorldName(), position2.getWorldName()));
            return;
        }
        if(selectionWorld != null && !selectionWorld.equals(world.getName())) {
            Util.tell(sender, String.format("&cYour selection is in world '%s', but the origin is in world '%s'.", selectionWorld, world.getName()));
            return;
        }
        Location originLocation = new Location(world, x, y, z);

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
