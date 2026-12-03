package com.desoi.structra.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.PluginManager;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.*;

@NotNullByDefault
public abstract class BaseCommand implements CommandExecutor, TabCompleter {

    private final Map<String, SubCommand> subCommands = new HashMap<>();

    protected BaseCommand() {}

    protected void register(SubCommand subCommand) {
        subCommands.put(key(subCommand.getName()), subCommand);
        subCommand.aliases().forEach(alias -> subCommands.put(key(alias), subCommand));
    }

    protected void unregister(SubCommand subCommand) {
        subCommands.remove(key(subCommand.getName()));
        subCommand.aliases().forEach(alias -> subCommands.remove(key(alias)));
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    protected void registerPermissions() {
        PluginManager pm = Bukkit.getPluginManager();

        for(SubCommand command : subCommands.values()) {
            if(command.getPermission() == null) {
                continue;
            }

            try {
                pm.addPermission(new Permission(command.getPermission()));
            } catch (IllegalArgumentException ignored) {}
        }
    }

    protected @Nullable SubCommand getSubCommand(String name) {
        return subCommands.get(key(name));
    }

    protected Set<SubCommand> getSubCommands() {
        return Set.copyOf(subCommands.values());
    }

    protected Set<String> getSubCommandNames() {
        return Set.copyOf(subCommands.keySet());
    }

    @Override
    public final boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        execute(sender, args);
        return true;
    }

    protected abstract void execute(CommandSender sender, String[] args);

    @Override
    public final List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return new ArrayList<>(suggest(sender, args));
    }

    protected Collection<String> suggest(CommandSender sender, String[] args) {
        String subCommandArg = args.length > 0 ? key(args[0]) : "";

        if(args.length <= 1) {
            return subCommands.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith(subCommandArg))
                    .filter(entry -> showTabComplete(sender, entry.getValue()))
                    .map(Map.Entry::getKey)
                    .sorted()
                    .toList();
        }

        SubCommand subCommand = subCommands.get(subCommandArg);
        if(subCommand == null || !showTabComplete(sender, subCommand)) {
            return List.of();
        }

        return subCommand.suggest(sender, args);
    }

    protected boolean showTabComplete(CommandSender sender, @Nullable SubCommand subCommand) {
        if(subCommand == null) {
            return false;
        }

        return subCommand.getPermission() == null
                || sender.hasPermission(subCommand.getPermission())
                || !subCommand.hideIfNoPermission();
    }
}
