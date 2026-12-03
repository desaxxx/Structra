package com.desoi.structra.command;

import com.desoi.structra.task.RunningTask;
import com.desoi.structra.task.RunningTasks;
import com.desoi.structra.util.Util;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Lists and stops running writes, pastes and undos. Without {@value #OTHERS_PERMISSION} a sender only sees and stops
 * their own.
 */
@NotNullByDefault
public class TerminateCommand implements SubCommand {

    public static final String OTHERS_PERMISSION = "structra.terminate.others";

    @Override
    public String getName() {
        return "terminate";
    }

    @Override
    public @Nullable String getPermission() {
        return "structra.terminate";
    }

    @Override
    public String usage() {
        return "/structra terminate [id|all]";
    }

    @Override
    public void execute(CommandSender sender, CommandArgs args) {
        List<RunningTask> visible = visibleTasks(sender);
        if (args.size() < 2) {
            list(sender, visible);
            return;
        }

        String arg = args.args().get(1);
        if (arg.equalsIgnoreCase("all")) {
            terminateAll(sender, visible);
            return;
        }

        int id = Util.parseInt(arg.startsWith("#") ? arg.substring(1) : arg, -1);
        RunningTask task = id > 0 ? RunningTasks.get(id) : null;
        if (task == null) {
            Util.tell(sender, "&cNo running task '" + arg + "'. Use /structra terminate to list them.");
            return;
        }
        if (!visible.contains(task)) {
            Util.tell(sender, "&cTask #" + id + " was started by " + task.getOwnerName() + "; you can't terminate it.");
            return;
        }
        if (!RunningTasks.terminate(task)) {
            Util.tell(sender, "&eTask #" + id + " is saving its file and can't be terminated now.");
            return;
        }
        Util.tell(sender, "&aTerminated task #" + id + ".");
    }

    private static List<RunningTask> visibleTasks(CommandSender sender) {
        boolean others = sender.hasPermission(OTHERS_PERMISSION);
        return RunningTasks.all().stream()
                .filter(task -> others || task.isOwnedBy(sender))
                .collect(Collectors.toList());
    }

    private static void list(CommandSender sender, List<RunningTask> tasks) {
        if (tasks.isEmpty()) {
            Util.tell(sender, "&eNo running tasks.");
            return;
        }
        List<String> lines = new ArrayList<>();
        lines.add("&eRunning tasks:");
        for (RunningTask task : tasks) {
            lines.add(String.format("&7#%d &f%s &7'%s' &8- &f%s %.1f%% &8(by %s)",
                    task.getId(), task.getKind().displayName(), task.getTarget(), task.getStage(), task.getProgress()*100, task.getOwnerName()));
        }
        lines.add("&7Use /structra terminate <id|all> to stop them.");
        Util.tell(sender, lines.toArray(new String[0]));
    }

    private static void terminateAll(CommandSender sender, List<RunningTask> tasks) {
        if (tasks.isEmpty()) {
            Util.tell(sender, "&eNo running tasks.");
            return;
        }
        int terminated = 0;
        List<String> busy = new ArrayList<>();
        for (RunningTask task : tasks) {
            if (RunningTasks.terminate(task)) {
                terminated++;
            } else {
                busy.add("#" + task.getId());
            }
        }
        Util.tell(sender, "&aTerminated " + terminated + " task(s).");
        if (!busy.isEmpty()) {
            Util.tell(sender, "&eSaving their file, can't be terminated now: " + String.join(", ", busy));
        }
    }

    @Override
    public Collection<String> suggest(CommandSender sender, String[] args) {
        if (args.length != 2) return List.of();
        List<String> options = Stream.concat(Stream.of("all"), visibleTasks(sender).stream().map(task -> String.valueOf(task.getId())))
                .collect(Collectors.toList());
        return CommandArgs.startingWith(options, args[1]);
    }
}
