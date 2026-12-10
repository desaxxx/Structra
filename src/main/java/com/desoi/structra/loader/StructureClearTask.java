package com.desoi.structra.loader;

import com.desoi.structra.Structra;
import com.desoi.structra.model.IInform;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.entityhandler.EntityCategory;
import com.desoi.structra.service.entityhandler.EntityOptions;
import com.desoi.structra.task.RunningTask;
import com.desoi.structra.task.RunningTasks;
import com.desoi.structra.util.Util;
import com.desoi.structra.util.Validate;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Clears an area to air in batches, the way a paste of an {@link AirStructureFile} would: the blocks follow the
 * loader's traversal order, and each entity the loader's {@link EntityOptions} allow is removed together with the
 * block it is in. Entities that are never saved (players, dropped items, experience orbs) are left alone, as are
 * entities that come into the area after the clear started.
 * <p>
 * With a history ({@link StructureLoader#saveHistory(Runnable)} first) the clear can be undone with
 * {@code pasteHistory}, which brings back the blocks and the removed entities.
 *
 * @since 2.0-beta5
 */
@NotNullByDefault
public class StructureClearTask implements IInform {

    private final StructureLoader structureLoader;
    private @Nullable HistoryChanges historyChanges;
    private boolean running = false;
    private boolean silent = false;
    private int removedEntities;

    public StructureClearTask(StructureLoader structureLoader) {
        Validate.notNull(structureLoader, "StructureLoader cannot be null");
        Validate.validate(structureLoader.getStructureFile() instanceof AirStructureFile, "Only an AirStructureFile can be cleared.");
        this.structureLoader = structureLoader;
    }

    @Override
    public CommandSender informer() {
        return structureLoader.informer();
    }

    @Override
    public boolean isSilent() {
        return silent;
    }

    @Override
    public void setSilent(boolean silent) {
        this.silent = silent;
    }

    public boolean isRunning() {
        return running;
    }

    /**
     * Execute with a complete task.
     * @param completeTask Task to run after completion.
     */
    public void execute(Runnable completeTask) {
        Validate.notNull(completeTask, "Complete task cannot be null.");
        if (running) {
            Util.tell(structureLoader.getExecutor(), "&cThis area is already being cleared!");
            return;
        }
        running = true;
        historyChanges = HistoryChanges.start(structureLoader);

        final String name = structureLoader.getStructureFile().getFile().getName();
        final RunningTask job = structureLoader.getJob() != null
                ? structureLoader.getJob()
                : RunningTasks.start(RunningTask.Kind.CLEAR, name, informer());
        job.setStage("clearing");
        job.setProgress(0f);
        final long startNanoTime = System.nanoTime();
        final List<Position> positions = structureLoader.getPositions();
        final int size = positions.size();
        final int batchSize = structureLoader.getBatchSize();
        final World world = structureLoader.getOriginWorld();
        final Map<String, List<Entity>> entitiesByBlock = collectEntities();
        removedEntities = 0;

        BukkitRunnable runnable = new BukkitRunnable() {
            int index = 0;

            @Override
            public void run() {
                float ratio = (float) index / size;
                job.setProgress(ratio);
                inform(String.format("&eClearing area in world '%s'... (%.1f%%)", world.getName(), ratio * 100));

                int end = Math.min(size, index + batchSize);
                for (; index < end; index++) {
                    Position position = positions.get(index);
                    Block block = world.getBlockAt(position.getX(), position.getY(), position.getZ());
                    if (block.getType() != Material.AIR) block.setType(Material.AIR, false); // false -> no physics

                    List<Entity> waiting = entitiesByBlock.remove(position.separatedByComma());
                    if (waiting != null) waiting.forEach(StructureClearTask.this::remove);
                }
                if (index < size) return;

                cancel();
                long elapsedMS = (System.nanoTime() - startNanoTime) / 1_000_000;
                inform(String.format("&eClearing area in world '%s'... (%.1f%%)", world.getName(), 100f));
                inform(String.format("&aCleared '%d blocks and %d entities' in world '%s' in %d ms", size, removedEntities, world.getName(), elapsedMS));
                updateHistoryFile();
                running = false;
                RunningTasks.finish(job);
                completeTask.run();
            }
        };
        // what was cleared stays; the history still records the area, so a terminated clear can be undone
        job.setTerminator(() -> {
            runnable.cancel();
            running = false;
            informIgnoreSilent(String.format("&cClearing '%s' was terminated at %.1f%%; what was cleared stays.", name, job.getProgress() * 100));
            updateHistoryFile();
        });
        runnable.runTaskTimer(Structra.getInstance(), structureLoader.getDelayTicks(), structureLoader.getPeriodTicks());
    }

    /**
     * Execute with no complete task.
     */
    public void execute() {
        execute(() -> {});
    }

    /** The entities to remove, by the block they are in ({@link Position#separatedByComma()} of world coordinates). */
    private Map<String, List<Entity>> collectEntities() {
        EntityOptions options = structureLoader.getEntityOptions();
        Map<String, List<Entity>> entities = new HashMap<>();
        if (!options.decorations() && !options.others()) return entities;

        World world = structureLoader.getOriginWorld();
        Position min = structureLoader.getMinPosition();
        Position max = structureLoader.getMaxPosition();
        BoundingBox area = BoundingBox.of(min.toLocation(world), max.copy().add(new Position(1, 1, 1)).toLocation(world));
        for (Entity entity : world.getNearbyEntities(area, e -> options.allows(EntityCategory.of(e.getType().name())))) {
            Position blockPosition = Position.fromLocation(entity.getLocation(), false);
            if (!inArea(blockPosition)) continue;
            entities.computeIfAbsent(blockPosition.separatedByComma(), k -> new ArrayList<>()).add(entity);
        }
        return entities;
    }

    /** Removes the entity unless it is already gone or has left the area. */
    private void remove(Entity entity) {
        if (!entity.isValid() || entity.getWorld() != structureLoader.getOriginWorld()) return;
        if (!inArea(Position.fromLocation(entity.getLocation(), false))) return;
        entity.remove();
        removedEntities++;
    }

    private boolean inArea(Position blockPosition) {
        Position min = structureLoader.getMinPosition();
        Position max = structureLoader.getMaxPosition();
        return blockPosition.getX() >= min.getX() && blockPosition.getX() <= max.getX()
                && blockPosition.getY() >= min.getY() && blockPosition.getY() <= max.getY()
                && blockPosition.getZ() >= min.getZ() && blockPosition.getZ() <= max.getZ();
    }

    private void updateHistoryFile() {
        if (historyChanges != null) historyChanges.write();
    }
}
