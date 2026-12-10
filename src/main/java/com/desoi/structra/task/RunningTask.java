package com.desoi.structra.task;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.UUID;

/**
 * A write, paste, undo or clear that is running, as {@code /structra terminate} lists it. A paste or clear that saves
 * its history first is one task through both stages.
 */
public final class RunningTask {

    public enum Kind {
        WRITE("writing"), PASTE("pasting"), UNDO("undoing"), CLEAR("clearing");

        private final String defaultStage;

        Kind(String defaultStage) {
            this.defaultStage = defaultStage;
        }

        public @NotNull String displayName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final int id;
    private final Kind kind;
    private final String target;
    private final CommandSender owner;
    private final @Nullable UUID ownerId;
    private String stage;
    private float progress;
    private @Nullable Runnable terminator;

    RunningTask(int id, @NotNull Kind kind, @NotNull String target, @NotNull CommandSender owner) {
        this.id = id;
        this.kind = kind;
        this.target = target;
        this.owner = owner;
        this.ownerId = owner instanceof Player player ? player.getUniqueId() : null;
        this.stage = kind.defaultStage;
    }

    public int getId() {
        return id;
    }

    public @NotNull Kind getKind() {
        return kind;
    }

    /** The file the task reads or writes; for a clear, the area. */
    public @NotNull String getTarget() {
        return target;
    }

    public @NotNull String getOwnerName() {
        return owner.getName();
    }

    /** Players are matched by UUID, so a task stays theirs after they rejoin. */
    public boolean isOwnedBy(@NotNull CommandSender sender) {
        if (sender instanceof Player player) return player.getUniqueId().equals(ownerId);
        return ownerId == null && owner == sender;
    }

    public @NotNull String getStage() {
        return stage;
    }

    public void setStage(@NotNull String stage) {
        this.stage = stage;
    }

    /** @return 0 to 1 */
    public float getProgress() {
        return progress;
    }

    public void setProgress(float progress) {
        this.progress = progress;
    }

    /**
     * What stops the current stage, or null while the task cannot be stopped (its file is being saved).
     * Called on the main thread by {@link RunningTasks#terminate(RunningTask)}, after the task left the registry.
     */
    public void setTerminator(@Nullable Runnable terminator) {
        this.terminator = terminator;
    }

    public boolean isTerminable() {
        return terminator != null;
    }

    @Nullable Runnable takeTerminator() {
        Runnable taken = terminator;
        terminator = null;
        return taken;
    }
}
