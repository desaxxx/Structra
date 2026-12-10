package com.desoi.structra.loader;

import com.desoi.structra.Structra;
import com.desoi.structra.history.HistoryFile;
import com.desoi.structra.history.HistoryLocks;
import com.desoi.structra.model.BlockTraversalOrder;
import com.desoi.structra.model.IInform;
import com.desoi.structra.model.Position;
import com.desoi.structra.model.Rotation;
import com.desoi.structra.service.entityhandler.EntityOptions;
import com.desoi.structra.task.RunningTask;
import com.desoi.structra.task.RunningTasks;
import com.desoi.structra.util.Validate;
import com.desoi.structra.writer.StructureWriteTask;
import com.desoi.structra.writer.StructureWriter;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@NotNullByDefault
public class StructureLoader implements IInform {

    private static long lastHistoryMillis;

    private final StructureFile structureFile;

    private final CommandSender executor;
    private final int delayTicks;
    private final int periodTicks;
    private final int batchSize;

    private final Location originLocation;
    private final World originWorld;
    private final Position minPosition;
    private final Position maxPosition;
    private final BlockTraversalOrder blockTraversalOrder;
    private final ArrayNode reorderedBlockDataNode;

    private final Rotation rotation;
    private final EntityOptions entityOptions; // TODO: need builder class for options
    private final List<Position> positions;

    private @Nullable String historyName; // null if no history was saved
    private @Nullable Set<UUID> historyEntityIds; // entities the history writer saved
    private @Nullable RunningTask job; // started by saveHistory, continued by the paste

    public StructureLoader(StructureFile structureFile,
                           CommandSender executor,
                           int delayTicks,
                           int periodTicks,
                           int batchSize,
                           Location originLocation,
                           BlockTraversalOrder blockTraversalOrder,
                           Rotation rotation,
                           EntityOptions entityOptions) {
        Validate.notNull(structureFile, "StructureFile cannot be null.");
        Validate.notNull(executor, "Executor cannot be null.");
        Validate.validate(delayTicks >= 0, "Delay ticks cannot be negative.");
        Validate.validate(periodTicks >= 0, "Period ticks cannot be negative.");
        Validate.validate(batchSize > 0, "Batch size must be positive.");
        Validate.notNull(originLocation, "Origin location cannot be null.");
        Validate.notNull(originLocation.getWorld(), "Origin world cannot be null.");
        Validate.notNull(blockTraversalOrder, "BlockTraversalOrder cannot be null.");
        Validate.notNull(rotation, "Rotation cannot be null.");
        Validate.notNull(entityOptions, "EntityOptions cannot be null.");

        this.structureFile = structureFile;
        this.executor = executor;
        this.delayTicks = delayTicks;
        this.periodTicks = periodTicks;
        this.batchSize = batchSize;

        this.originLocation = originLocation.clone();
        this.originWorld = originLocation.getWorld();

        this.rotation = rotation;
        int actualSizeX = (rotation == Rotation.CW_90 || rotation == Rotation.CW_270) ? structureFile.getZSize() : structureFile.getXSize();
        int actualSizeZ = (rotation == Rotation.CW_90 || rotation == Rotation.CW_270) ? structureFile.getXSize() : structureFile.getZSize();
        Position rotatedRelative = structureFile.getRelative().rotateRelative(rotation, structureFile.getXSize(), structureFile.getZSize());
        this.entityOptions = entityOptions;

        this.minPosition = rotatedRelative.copy().add(Position.fromLocation(this.originLocation, false));
        this.maxPosition = minPosition.copy().add(new Position(actualSizeX-1, structureFile.getYSize()-1, actualSizeZ-1));

        this.blockTraversalOrder = blockTraversalOrder;
        this.positions = new ArrayList<>(blockTraversalOrder.getPositions(minPosition, maxPosition));
        // an air structure holds no blocks (see AirStructureFile); its clear task only needs the positions
        this.reorderedBlockDataNode = structureFile instanceof AirStructureFile
                ? JsonNodeFactory.instance.arrayNode()
                : blockTraversalOrder.buildOrderedBlockData(
                this.positions,
                this.minPosition,
                rotation,
                structureFile.getBlockDataNode(),
                structureFile.getXSize(),
                structureFile.getYSize(),
                structureFile.getZSize()
        );
    }

    /** @since 2.0-beta2; pastes without rotation and with every entity, as 2.0-beta2 did */
    public StructureLoader(StructureFile structureFile, CommandSender executor, int delayTicks, int periodTicks, int batchSize, Location originLocation, BlockTraversalOrder blockTraversalOrder) {
        this(structureFile, executor, delayTicks, periodTicks, batchSize, originLocation, blockTraversalOrder, Rotation.NONE, EntityOptions.ALL);
    }

    /** @since 2.0-beta3 */
    public StructureLoader(StructureFile structureFile, CommandSender executor, int delayTicks, int periodTicks, int batchSize, Location originLocation, BlockTraversalOrder blockTraversalOrder, EntityOptions entityOptions) {
        this(structureFile, executor, delayTicks, periodTicks, batchSize, originLocation, blockTraversalOrder, Rotation.NONE, entityOptions);
    }

    public StructureLoader(HistoryFile historyFile, CommandSender executor, int delayTicks, int periodTicks, int batchSize, BlockTraversalOrder blockTraversalOrder) {
        this(historyFile, executor, delayTicks, periodTicks, batchSize, historyFile.getOriginLocation(), blockTraversalOrder, EntityOptions.ALL);
    }

    @Override
    public CommandSender informer() {
        return executor;
    }

    private boolean silent = false;
    @Override
    public boolean isSilent() {
        return silent;
    }
    @Override
    public void setSilent(boolean silent) {
        this.silent = silent;
    }

    /**
     * Validates file version.
     * @since 1.1
     */
    public void validateVersion() {
        String fileVersion = structureFile.getVersion();
        String pluginVersion = StructureWriter.WRITER_VERSION;
        Validate.validate(fileVersion.equals(pluginVersion),
                String.format("Structra file version mismatch! " +
                        "File version: %s, Plugin version: %s. " +
                        "This structure file cannot be loaded with the current plugin version. " +
                        "Please downgrade your plugin or regenerate the structra file."
                ,fileVersion, pluginVersion)
        );
    }

    /**
     * Create a {@link StructurePasteTask} for the loader.
     * @return Paste task object
     * @since 1.1
     */
    public StructurePasteTask createPasteTask() {
        return new StructurePasteTask(this);
    }

    /**
     * Create a {@link StructureClearTask} for the loader; its structure file must be an {@link AirStructureFile}.
     * @return Clear task object
     * @since 2.0-beta5
     */
    public StructureClearTask createClearTask() {
        return new StructureClearTask(this);
    }

    /**
     * Save current region as Structra to history folder.
     * @param completeTask Runnable to run after completing history save process
     * @since 1.0-SNAPSHOT
     */
    public void saveHistory(Runnable completeTask) {
        Validate.validate(!structureFile.isHistoryFile(), "You cannot save history of a history file.");
        Validate.validate(historyName == null, "You cannot save a history more than once.");
        //Validate.validate(pasteTask == null || !pasteTask.isRunning(), "You cannot save history while loader is running.");

        long now = Math.max(System.currentTimeMillis(), lastHistoryMillis+1);
        lastHistoryMillis = now;
        this.historyName = String.format("history_%s", new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss-SSS").format(new Date(now)));
        HistoryLocks.lock(historyName);
        File file = new File(Structra.getInstance().getHistoryFolder(), historyName + Structra.FILE_EXTENSION);

        StructureWriter writer = new StructureWriter(file, executor, minPosition, maxPosition, originLocation, delayTicks, periodTicks, batchSize, EntityOptions.ALL, true);
        this.historyEntityIds = writer.getSavedEntityIds();
        StructureWriteTask writerTask = writer.createWriteTask();
        writerTask.setSilent(true);

        boolean clear = structureFile instanceof AirStructureFile;
        RunningTask job = RunningTasks.start(clear ? RunningTask.Kind.CLEAR : RunningTask.Kind.PASTE, structureFile.getFile().getName(), executor);
        job.setStage("saving history");
        this.job = job;
        final String lock = historyName;
        writerTask.setJob(job);
        writerTask.setOnTerminate(() -> {
            HistoryLocks.unlock(lock);
            informIgnoreSilent(clear
                    ? String.format("&cClearing '%s' was terminated while saving its history; nothing was cleared.", structureFile.getFile().getName())
                    : String.format("&cPasting '%s' was terminated while saving its history; nothing was pasted.", structureFile.getFile().getName()));
        });
        writerTask.execute(completeTask);
    }

    /** The task {@link #saveHistory(Runnable)} started for this paste; null without a history. */
    public @Nullable RunningTask getJob() {
        return job;
    }

    public StructureFile getStructureFile() {
        return structureFile;
    }

    public CommandSender getExecutor() {
        return executor;
    }

    public int getDelayTicks() {
        return delayTicks;
    }

    public int getPeriodTicks() {
        return periodTicks;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public Location getOriginLocation() {
        return originLocation;
    }

    public World getOriginWorld() {
        return originWorld;
    }

    public Position getMinPosition() {
        return minPosition;
    }

    public Position getMaxPosition() {
        return maxPosition;
    }

    public BlockTraversalOrder getBlockTraversalOrder() {
        return blockTraversalOrder;
    }

    public ArrayNode getReorderedBlockDataNode() {
        return reorderedBlockDataNode;
    }

    public Rotation getRotation() {
        return rotation;
    }

    public EntityOptions getEntityOptions() {
        return entityOptions;
    }

    public List<Position> getPositions() {
        return positions;
    }

    public @Nullable Set<UUID> getHistoryEntityIds() {
        return historyEntityIds;
    }

    public @Nullable String getHistoryName() {
        return historyName;
    }
}
