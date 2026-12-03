package com.desoi.structra.command;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@NotNullByDefault
public interface SubCommand {

    String getName();
    default Collection<String> aliases() {
        return List.of();
    }
    @Nullable String getPermission();
    default boolean isPlayerOnly() {
        return false;
    }
    default boolean hideIfNoPermission() {
        return true;
    }
    /** Arguments needed including the sub command name itself, e.g. 2 for {@code delete <file>}. */
    default int minArgs() {
        return 1;
    }
    /** Shown when fewer than {@link #minArgs()} arguments are given. */
    default String usage() {
        return "/structra " + getName();
    }
    default void tellUsage(CommandSender sender) {
        sender.sendMessage("Usage: " + usage());
    }
    /** A flag key as {@link #usage()} spells it (e.g. {@code --batchsize -> --batchSize}), or the key itself. */
    default String flagName(String key) {
        for (String token : usage().split("[\\s\\[\\]]+")) {
            if (token.equalsIgnoreCase(key)) return token;
        }
        return key;
    }
    /** Canonical lower-case names of the flags that take a value, e.g. {@code --rotate}. */
    default Set<String> valuedFlags() {
        return Set.of();
    }
    /** Lower-case flag alias to its canonical name, e.g. {@code -r -> --rotate}. */
    default Map<String, String> flagAliases() {
        return Map.of();
    }

    void execute(CommandSender sender, CommandArgs args);
    Collection<String> suggest(CommandSender sender, String[] args);

    default Collection<String> suggestPlayerNames(String arg) {
        return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(arg.toLowerCase(Locale.ROOT)))
                .toList();
    }
}
