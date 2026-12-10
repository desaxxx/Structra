package com.desoi.structra.command;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNullByDefault;

import java.util.Locale;

/**
 * @since 1.0-SNAPSHOT
 */
@NotNullByDefault
public class MainCommand extends BaseCommand {

    /**
     * Structra command syntax.
     *
     * <p><b>Selection</b></p>
     * <ul>
     *   <li><code>/structra tool</code></li>
     *   <li><code>/structra pos1 [x y z world]</code> (player)</li>
     *   <li><code>/structra pos1 x y z world</code> (console)</li>
     *   <li><code>/structra pos2 [x y z world]</code> (player)</li>
     *   <li><code>/structra pos2 x y z world</code> (console)</li>
     * </ul>
     *
     * <p><b>Write</b></p>
     * <ul>
     *   <li><code>/structra write &lt;file&gt; [batchSize] [x y z world]</code> (player)</li>
     *   <li><code>/structra write &lt;file&gt; x y z world [batchSize]</code> (console)</li>
     * </ul>
     *
     * <p><b>Paste</b></p>
     * <ul>
     *   <li><code>/structra paste &lt;file&gt; &lt;batchSize&gt; [x y z world]</code> (player)</li>
     *   <li><code>/structra paste &lt;file&gt; x y z world [batchSize]</code> (console)</li>
     * </ul>
     *
     * <p>Additional paste flags:</p>
     * <ul>
     *   <li><code>--skipHistory</code></li>
     *   <li><code>--rotate &lt;90|180|270&gt;</code></li>
     * </ul>
     *
     * <p><b>History</b></p>
     * <ul>
     *   <li><code>/structra pasteHistory &lt;file&gt; [batchSize]</code></li>
     * </ul>
     *
     * <p><b>Clear</b></p>
     * <ul>
     *   <li><code>/structra clear [--batchSize &lt;n&gt;] [--skipHistory] [--skipDecorations] [--skipEntities]</code>
     *   (the selected area)</li>
     * </ul>
     *
     * <p><b>Delete</b></p>
     * <ul>
     *   <li><code>/structra delete &lt;file&gt;</code></li>
     * </ul>
     *
     * <p><b>Running tasks</b></p>
     * <ul>
     *   <li><code>/structra terminate</code> (list)</li>
     *   <li><code>/structra terminate &lt;id|all&gt;</code></li>
     * </ul>
     */
    public MainCommand() {
        register(new ToolCommand());
        register(new PosCommand());
        register(new WriteCommand());
        register(new PasteCommand());
        register(new PasteHistoryCommand());
        register(new ClearCommand());
        register(new DeleteCommand());
        register(new TerminateCommand());

        registerPermissions();
    }

    @Override
    protected void execute(CommandSender sender, String[] args) {
        if(args.length == 0) {
            sender.sendMessage("Invalid command.");
            return;
        }

        SubCommand subCommand = getSubCommand(args[0].toLowerCase(Locale.ROOT));
        if(subCommand == null) {
            sender.sendMessage("Invalid command.");
            return;
        }

        if(subCommand.isPlayerOnly() && !(sender instanceof Player)) {
            sender.sendMessage("Only players can use this command.");
            return;
        }

        if(subCommand.getPermission() != null && !sender.hasPermission(subCommand.getPermission())) {
            sender.sendMessage("You do not have permission to use this command.");
            return;
        }

        CommandArgs parsed = CommandArgs.from(args, subCommand.valuedFlags(), subCommand.flagAliases());
        if(!parsed.missingValues().isEmpty()) {
            sender.sendMessage("Missing value for " + String.join(", ", parsed.missingValues().stream().map(subCommand::flagName).toList()));
            return;
        }

        if(parsed.size() < subCommand.minArgs()) {
            subCommand.tellUsage(sender);
            return;
        }

        subCommand.execute(sender, parsed);
    }
}
