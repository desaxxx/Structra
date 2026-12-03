package com.desoi.structra.command;

import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.*;

@NotNullByDefault
public record CommandArgs(List<String> args, Map<String, @Nullable String> flags, List<String> missingValues) {

    public static CommandArgs from(String[] commandArgs) {
        return from(commandArgs, Set.of(), Map.of());
    }

    public static CommandArgs from(String[] commandArgs, Set<String> valuedFlags, Map<String, String> flagAliases) {
        List<String> args = new ArrayList<>();
        Map<String, @Nullable String> flags = new LinkedHashMap<>();
        List<String> missingValues = new ArrayList<>();

        for (int i = 0; i < commandArgs.length; i++) {
            String token = commandArgs[i];
            if (!isFlag(token)) {
                args.add(token);
                continue;
            }

            int eq = token.indexOf('=');
            if (eq > 0) {
                String key = key(token.substring(0, eq), flagAliases);
                String value = token.substring(eq + 1);
                if (valuedFlags.contains(key) && value.isEmpty()) {
                    missingValues.add(key);
                } else {
                    flags.put(key, value);
                }
                continue;
            }

            String key = key(token, flagAliases);
            if (!valuedFlags.contains(key)) {
                flags.put(key, null);
            } else if (i + 1 < commandArgs.length && !isFlag(commandArgs[i + 1])) {
                flags.put(key, commandArgs[++i]);
            } else {
                missingValues.add(key);
            }
        }

        return new CommandArgs(List.copyOf(args), Collections.unmodifiableMap(flags), List.copyOf(missingValues));
    }

    /** The arguments before the token being completed: flags anywhere are told apart from positional arguments. */
    public static CommandArgs beforeLast(String[] commandArgs, Set<String> valuedFlags, Map<String, String> flagAliases) {
        return from(Arrays.copyOf(commandArgs, Math.max(0, commandArgs.length - 1)), valuedFlags, flagAliases);
    }

    /** Whether the token being completed is a flag ({@code -} alone included), not a negative number. */
    public static boolean isTypingFlag(String token) {
        return token.equals("-") || isFlag(token);
    }

    /** The options starting with the token, ignoring case. */
    public static List<String> startingWith(Collection<String> options, String token) {
        String prefix = token.toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }

    static boolean isFlag(String token) {
        return token.length() > 1 && token.charAt(0) == '-' && !Character.isDigit(token.charAt(1));
    }

    private static String key(String flag, Map<String, String> flagAliases) {
        String lower = flag.toLowerCase(Locale.ROOT);
        return flagAliases.getOrDefault(lower, lower);
    }

    public boolean has(String flag) {
        return flags.containsKey(flag.toLowerCase(Locale.ROOT));
    }

    public @Nullable String value(String flag) {
        return flags.get(flag.toLowerCase(Locale.ROOT));
    }

    public @Nullable String arg(int index) {
        return index < args.size() ? args.get(index) : null;
    }

    public String arg(int index, String def) {
        String arg = arg(index);
        return arg == null ? def : arg;
    }

    public int size() {
        return args.size();
    }
}
