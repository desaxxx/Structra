package com.desoi.structra.testutil;

import net.kyori.adventure.key.Key;
import org.bukkit.Art;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ArmorStand.LockType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Hanging;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.ArmorStandMock;
import org.mockbukkit.mockbukkit.entity.EntityMock;
import org.mockbukkit.mockbukkit.entity.GlowItemFrameMock;
import org.mockbukkit.mockbukkit.entity.ItemFrameMock;
import org.mockbukkit.mockbukkit.entity.PaintingMock;
import org.mockbukkit.mockbukkit.entity.ZombieMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import org.bukkit.inventory.EquipmentSlot;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A MockBukkit world whose armor stands and zombies implement the entity methods MockBukkit
 * leaves unimplemented but the entity handlers call (visible by default, item pickup, waypoint,
 * armor stand equipment locks).
 * Without them every write/paste with entities aborts with UnimplementedOperationException.
 * <p>
 * Item frames are spawned like Paper 26.3 does: the frame faces away from the first solid block next to it (a floor
 * or ceiling too), and spawning without one is not rejected (the server breaks the frame about 100 ticks later).
 * {@link #wasSupportedWhenHung(Entity)} tells whether the block behind the frame was solid when its facing was last set.
 * <p>
 * Paintings follow vanilla's placement: the painting keeps the block it was spawned in, and its location is recomputed
 * from that block, its facing and its art size whenever one of them changes (even sizes move the center half a block
 * counter-clockwise / up). It counts as supported when every block behind it is solid.
 */
public class EntityTestWorld extends WorldMock {

    public static EntityTestWorld add(ServerMock server, String name) {
        EntityTestWorld world = new EntityTestWorld();
        world.setName(name);
        server.addWorld(world);
        return world;
    }

    /** Spawning this type throws, like a server rejecting the spawn. */
    public @Nullable EntityType failOn;
    /** The {@code randomizeData} argument of the last {@link #spawnEntity(Location, EntityType, boolean)} per type. */
    public final java.util.Map<EntityType, Boolean> randomizeData = new java.util.EnumMap<>(EntityType.class);

    @Override
    public Entity spawnEntity(@NotNull Location loc, @NotNull EntityType type, boolean randomizeData) {
        this.randomizeData.put(type, randomizeData);
        return spawnEntity(loc, type);
    }

    @Override
    public @NotNull Entity spawnEntity(@NotNull Location loc, @NotNull EntityType type) {
        if (type == failOn) throw new IllegalArgumentException("Cannot spawn " + type + " (test)");
        ServerMock server = MockBukkit.getMock();
        EntityMock entity = switch (type) {
            case ARMOR_STAND -> new TestArmorStand(server, UUID.randomUUID());
            case ZOMBIE -> new TestZombie(server, UUID.randomUUID());
            case ITEM_FRAME -> new TestItemFrame(server, UUID.randomUUID());
            case GLOW_ITEM_FRAME -> new TestGlowItemFrame(server, UUID.randomUUID());
            case PAINTING -> new TestPainting(server, UUID.randomUUID());
            default -> null;
        };
        if (entity == null) return super.spawnEntity(loc, type);
        Location location = loc.clone();
        location.setWorld(this);
        entity.setLocation(location);
        if (entity instanceof TestPainting painting) painting.hangingBlock = location.getBlock();
        if (entity instanceof Hanging hanging) {
            BlockFace facing = freeFace(location.getBlock());
            hanging.setFacingDirection(facing == null ? HANGING_FACES[0] : facing, true);
        }
        return addEntity(entity);
    }

    public static boolean wasSupportedWhenHung(Entity entity) {
        if (!(entity instanceof SupportTracking tracking)) throw new IllegalArgumentException("not a test hanging entity: " + entity);
        return tracking.wasSupportedWhenHung();
    }

    private interface SupportTracking {
        boolean wasSupportedWhenHung();
    }

    private static boolean isSupported(Hanging hanging) {
        Location location = hanging.getLocation();
        return location.getWorld() != null && location.getBlock().getRelative(hanging.getAttachedFace()).getType().isSolid();
    }

    private static final BlockFace[] HANGING_FACES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN};

    /** A direction the frame can face: the block on the opposite side is solid. */
    private static @Nullable BlockFace freeFace(Block block) {
        for (BlockFace face : HANGING_FACES) {
            if (block.getRelative(face.getOppositeFace()).getType().isSolid()) return face;
        }
        return null;
    }

    public static class TestPainting extends PaintingMock implements SupportTracking {
        private boolean visibleByDefault = true;
        private boolean supportedWhenHung;
        private @Nullable Block hangingBlock;

        public TestPainting(ServerMock server, UUID uuid) { super(server, uuid); }

        @Override
        public boolean setFacingDirection(@NotNull BlockFace face, boolean force) {
            boolean changed = super.setFacingDirection(face, force);
            hang();
            return changed;
        }

        @Override
        public boolean setArt(@NotNull Art art, boolean force) {
            boolean changed = super.setArt(art, force);
            hang();
            return changed;
        }

        private void hang() {
            if (hangingBlock == null) return;
            BlockFace facing = getFacing();
            BlockFace along = counterClockwise(facing);
            int width = getArt().getBlockWidth();
            int height = getArt().getBlockHeight();
            double alongOffset = width % 2 == 0 ? 0.5 : 0;
            double upOffset = height % 2 == 0 ? 0.5 : 0;
            Location center = hangingBlock.getLocation().clone().add(0.5, 0.5, 0.5)
                    .add(along.getModX() * alongOffset, upOffset, along.getModZ() * alongOffset)
                    .subtract(facing.getModX() * 0.46875, 0, facing.getModZ() * 0.46875);
            setLocation(center);

            supportedWhenHung = true;
            for (int i = 0; i < width; i++) {
                for (int j = 0; j < height; j++) {
                    double a = i - (width - 1) / 2.0;
                    double u = j - (height - 1) / 2.0;
                    Block tile = center.clone().add(along.getModX() * a, u, along.getModZ() * a).getBlock();
                    if (!tile.getRelative(getAttachedFace()).getType().isSolid()) supportedWhenHung = false;
                }
            }
        }

        private static BlockFace counterClockwise(BlockFace facing) {
            return switch (facing) {
                case NORTH -> BlockFace.WEST;
                case WEST -> BlockFace.SOUTH;
                case SOUTH -> BlockFace.EAST;
                default -> BlockFace.NORTH;
            };
        }

        @Override public boolean wasSupportedWhenHung() { return supportedWhenHung; }
        @Override public boolean isVisibleByDefault() { return visibleByDefault; }
        @Override public void setVisibleByDefault(boolean visible) { this.visibleByDefault = visible; }
    }

    public static class TestItemFrame extends ItemFrameMock implements SupportTracking {
        private boolean visibleByDefault = true;
        private boolean supportedWhenHung;

        /** Set when the frame lies on a floor or ceiling, which Paper allows for item frames but MockBukkit does not. */
        private @Nullable BlockFace verticalFacing;

        public TestItemFrame(ServerMock server, UUID uuid) { super(server, uuid); }

        @Override
        public boolean setFacingDirection(@NotNull BlockFace face, boolean force) {
            boolean changed;
            if (face == BlockFace.UP || face == BlockFace.DOWN) {
                changed = verticalFacing != face;
                verticalFacing = face;
            } else {
                verticalFacing = null;
                changed = super.setFacingDirection(face, force);
            }
            supportedWhenHung = isSupported(this);
            return changed;
        }

        @Override
        public @NotNull BlockFace getFacing() {
            return verticalFacing != null ? verticalFacing : super.getFacing();
        }

        @Override public boolean wasSupportedWhenHung() { return supportedWhenHung; }

        @Override public boolean isVisibleByDefault() { return visibleByDefault; }
        @Override public void setVisibleByDefault(boolean visible) { this.visibleByDefault = visible; }
    }

    public static class TestGlowItemFrame extends GlowItemFrameMock implements SupportTracking {
        private boolean visibleByDefault = true;
        private boolean supportedWhenHung;

        /** Set when the frame lies on a floor or ceiling, which Paper allows for item frames but MockBukkit does not. */
        private @Nullable BlockFace verticalFacing;

        public TestGlowItemFrame(ServerMock server, UUID uuid) { super(server, uuid); }

        @Override
        public boolean setFacingDirection(@NotNull BlockFace face, boolean force) {
            boolean changed;
            if (face == BlockFace.UP || face == BlockFace.DOWN) {
                changed = verticalFacing != face;
                verticalFacing = face;
            } else {
                verticalFacing = null;
                changed = super.setFacingDirection(face, force);
            }
            supportedWhenHung = isSupported(this);
            return changed;
        }

        @Override
        public @NotNull BlockFace getFacing() {
            return verticalFacing != null ? verticalFacing : super.getFacing();
        }

        @Override public boolean wasSupportedWhenHung() { return supportedWhenHung; }

        @Override public boolean isVisibleByDefault() { return visibleByDefault; }
        @Override public void setVisibleByDefault(boolean visible) { this.visibleByDefault = visible; }
    }

    public static class TestArmorStand extends ArmorStandMock {
        private boolean visibleByDefault = true;
        private boolean canPickupItems;
        private @Nullable Color waypointColor;
        private Key waypointStyle = Key.key("minecraft", "default");

        private final Set<String> equipmentLocks = new HashSet<>();

        public TestArmorStand(ServerMock server, UUID uuid) { super(server, uuid); }

        @Override public boolean hasEquipmentLock(@NotNull EquipmentSlot slot, @NotNull LockType type) { return equipmentLocks.contains(slot + ":" + type); }
        @Override public void addEquipmentLock(@NotNull EquipmentSlot slot, @NotNull LockType type) { equipmentLocks.add(slot + ":" + type); }
        @Override public void removeEquipmentLock(@NotNull EquipmentSlot slot, @NotNull LockType type) { equipmentLocks.remove(slot + ":" + type); }

        @Override public boolean isVisibleByDefault() { return visibleByDefault; }
        @Override public void setVisibleByDefault(boolean visible) { this.visibleByDefault = visible; }
        @Override public boolean getCanPickupItems() { return canPickupItems; }
        @Override public void setCanPickupItems(boolean pickup) { this.canPickupItems = pickup; }
        @Override public @Nullable Color getWaypointColor() { return waypointColor; }
        @Override public void setWaypointColor(@Nullable Color color) { this.waypointColor = color; }
        @Override public @NotNull Key getWaypointStyle() { return waypointStyle; }
        @Override public void setWaypointStyle(@Nullable Key style) { this.waypointStyle = style == null ? Key.key("minecraft", "default") : style; }
    }

    public static class TestZombie extends ZombieMock {
        private boolean visibleByDefault = true;
        private boolean canPickupItems;
        private @Nullable Color waypointColor;
        private Key waypointStyle = Key.key("minecraft", "default");

        public TestZombie(ServerMock server, UUID uuid) { super(server, uuid); }

        @Override public boolean isVisibleByDefault() { return visibleByDefault; }
        @Override public void setVisibleByDefault(boolean visible) { this.visibleByDefault = visible; }
        @Override public boolean getCanPickupItems() { return canPickupItems; }
        @Override public void setCanPickupItems(boolean pickup) { this.canPickupItems = pickup; }
        @Override public @Nullable Color getWaypointColor() { return waypointColor; }
        @Override public void setWaypointColor(@Nullable Color color) { this.waypointColor = color; }
        @Override public @NotNull Key getWaypointStyle() { return waypointStyle; }
        @Override public void setWaypointStyle(@Nullable Key style) { this.waypointStyle = style == null ? Key.key("minecraft", "default") : style; }
    }
}
