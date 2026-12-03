package com.desoi.structra.command;

import com.desoi.structra.Structra;
import com.desoi.structra.model.Position;
import com.desoi.structra.service.Cache;
import com.desoi.structra.service.entityhandler.EntityService;
import com.desoi.structra.service.entityhandler.IEntityHandler;
import com.desoi.structra.testutil.EntityTestWorld;
import com.desoi.structra.testutil.Ticks;
import com.desoi.structra.util.JsonHelper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Rotation;
import org.bukkit.inventory.ItemStack;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemFrame;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Write/paste of item frames. The structure is 2x1x2 at y = 64: a stone wall at (0, 64, 1) and a frame in the
 * block in front of it, (0, 64, 0), hanging on the wall and facing north. In the block order (x, then y, then z)
 * the wall comes after the frame's block.
 * Items are not covered: MockBukkit cannot serialize an ItemStack.
 */
class ItemFrameTest {

    private ServerMock server;
    private Structra plugin;
    private PlayerMock player;
    private World world;
    private final List<String> messages = new ArrayList<>();

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(Structra.class);
        world = EntityTestWorld.add(server, "world");
        player = server.addPlayer();
        player.setOp(true);
        player.teleport(new Location(world, 0, 64, 0));
        Cache.getSelections(player).setPosition1(new Position(0, 64, 0, "world"));
        Cache.getSelections(player).setPosition2(new Position(1, 64, 1, "world"));
        clearAround(0, 64, 0);
        clearAround(100, 64, 100);
        world.getBlockAt(0, 64, 1).setType(Material.STONE);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    /** Air in and around the 2x1x2 area, so the only support a frame can find is the wall. */
    private void clearAround(int x, int y, int z) {
        for (int dx = -1; dx <= 2; dx++)
            for (int dy = -1; dy <= 1; dy++)
                for (int dz = -1; dz <= 2; dz++)
                    world.getBlockAt(x + dx, y + dy, z + dz).setType(Material.AIR);
    }

    private ItemFrame spawnFrame(EntityType type) {
        ItemFrame frame = (ItemFrame) world.spawnEntity(new Location(world, 0.5, 64.5, 0.97), type);
        assertEquals(BlockFace.NORTH, frame.getFacing(), "precondition: frame hangs on the wall");
        return frame;
    }

    private void drainMessages() {
        String message;
        while ((message = player.nextMessage()) != null) messages.add(message);
    }

    private JsonNode write() throws IOException {
        player.performCommand("structra write frame -b 1000");
        File file = new File(plugin.getSavesFolder(), "frame" + Structra.FILE_EXTENSION);
        Ticks.runUntil(server, file::exists);
        for (Entity e : new ArrayList<>(world.getEntities())) {
            if (e.getType() != EntityType.PLAYER) e.remove();
        }
        return JsonHelper.OBJECT_MAPPER.readTree(file);
    }

    private JsonNode savedFrame(JsonNode root) {
        List<JsonNode> frames = new ArrayList<>();
        root.path("Entities").forEach(list -> list.forEach(frames::add));
        assertEquals(1, frames.size(), "saved entities: " + root.path("Entities"));
        return frames.get(0);
    }

    /** Pastes "frame" at (100, 64, 100) and returns the pasted item frames. */
    private List<ItemFrame> paste(String... flags) {
        drainMessages();
        messages.clear();
        player.teleport(new Location(world, 100, 64, 100));
        player.performCommand(("structra paste frame -b 1000 --skipHistory " + String.join(" ", flags)).trim());
        Ticks.runUntil(server, this::pasteFinished);
        return pastedFrames();
    }

    private boolean pasteFinished() {
        drainMessages();
        return messages.stream().anyMatch(m -> m.contains("Pasted '"));
    }

    private List<ItemFrame> pastedFrames() {
        List<ItemFrame> frames = new ArrayList<>();
        for (Entity e : world.getEntities()) {
            if (e.isValid() && e instanceof ItemFrame frame && e.getLocation().getX() >= 50) frames.add(frame);
        }
        return frames;
    }

    // --- write ---

    @Test
    void writeSavesTheItemFrameFields() throws IOException {
        ItemFrame frame = spawnFrame(EntityType.ITEM_FRAME);
        frame.setRotation(Rotation.CLOCKWISE);
        frame.setFixed(true);
        frame.setVisible(false);
        frame.setItemDropChance(0.5f);

        JsonNode saved = savedFrame(write());

        assertEquals("ITEM_FRAME", saved.path("Type").asText());
        assertEquals("CLOCKWISE", saved.path("Rotation").asText(), "saved: " + saved);
        assertTrue(saved.path("Fixed").asBoolean(), "saved: " + saved);
        assertFalse(saved.path("Visible").asBoolean(true), "saved: " + saved);
        assertEquals(0.5, saved.path("ItemDropChance").asDouble(), 1e-6, "saved: " + saved);
    }

    // --- paste ---

    @Test
    void pasteRestoresTheItemFrameFields() throws IOException {
        ItemFrame frame = spawnFrame(EntityType.ITEM_FRAME);
        frame.setRotation(Rotation.CLOCKWISE);
        frame.setFixed(true);
        frame.setVisible(false);
        frame.setItemDropChance(0.5f);
        write();

        List<ItemFrame> pasted = paste();

        assertEquals(1, pasted.size());
        ItemFrame p = pasted.get(0);
        assertEquals(EntityType.ITEM_FRAME, p.getType());
        assertEquals(Rotation.CLOCKWISE, p.getRotation());
        assertTrue(p.isFixed());
        assertFalse(p.isVisible());
        assertEquals(0.5f, p.getItemDropChance(), 1e-6f);
    }

    @Test
    void pastedFrameHangsOnThePastedWall() throws IOException {
        spawnFrame(EntityType.ITEM_FRAME);
        write();

        List<ItemFrame> pasted = paste();

        assertEquals(1, pasted.size());
        assertEquals(BlockFace.NORTH, pasted.get(0).getFacing());
        assertEquals(Material.STONE, pasted.get(0).getLocation().getBlock().getRelative(BlockFace.SOUTH).getType());
        assertTrue(EntityTestWorld.wasSupportedWhenHung(pasted.get(0)), "frame spawned before its wall was placed");
    }

    @Test
    void rotatedPasteRotatesTheFacing() throws IOException {
        spawnFrame(EntityType.ITEM_FRAME);
        write();

        List<ItemFrame> pasted = paste("--rotate", "90");

        assertEquals(1, pasted.size());
        assertEquals(BlockFace.EAST, pasted.get(0).getFacing());
        assertTrue(EntityTestWorld.wasSupportedWhenHung(pasted.get(0)), "frame spawned before its wall was placed");
    }

    /** A frame on the floor at (0, 64, 0), facing up, standing on stone outside the structure. */
    private ItemFrame spawnFloorFrame() {
        world.getBlockAt(0, 64, 1).setType(Material.AIR);
        world.getBlockAt(0, 63, 0).setType(Material.STONE);
        ItemFrame frame = (ItemFrame) world.spawnEntity(new Location(world, 0.5, 64.03, 0.5), EntityType.ITEM_FRAME);
        frame.setFacingDirection(BlockFace.UP, true);
        assertEquals(BlockFace.UP, frame.getFacing(), "precondition: frame lies on the floor");
        return frame;
    }

    @Test
    void rotatedPasteTurnsTheItemOfAFloorFrame() throws IOException {
        spawnFloorFrame().setRotation(Rotation.CLOCKWISE_45);
        write();
        world.getBlockAt(101, 63, 100).setType(Material.STONE);

        List<ItemFrame> pasted = paste("--rotate", "90");

        assertEquals(1, pasted.size());
        assertEquals(BlockFace.UP, pasted.get(0).getFacing());
        assertEquals(Rotation.CLOCKWISE_135, pasted.get(0).getRotation());
    }

    @Test
    void rotatedPasteTurnsAMapOnTheFloorByOneStep() throws IOException {
        ItemFrame frame = spawnFloorFrame();
        frame.setItem(new ItemStack(Material.FILLED_MAP));
        write();
        world.getBlockAt(101, 63, 100).setType(Material.STONE);

        List<ItemFrame> pasted = paste("--rotate", "90");

        assertEquals(1, pasted.size());
        assertEquals(Material.FILLED_MAP, pasted.get(0).getItem().getType());
        assertEquals(Rotation.CLOCKWISE_45, pasted.get(0).getRotation());
    }

    @Test
    void rotatedPasteKeepsTheItemRotationOfAWallFrame() throws IOException {
        spawnFrame(EntityType.ITEM_FRAME).setRotation(Rotation.CLOCKWISE_45);
        write();

        List<ItemFrame> pasted = paste("--rotate", "90");

        assertEquals(1, pasted.size());
        assertEquals(Rotation.CLOCKWISE_45, pasted.get(0).getRotation());
    }

    @Test
    void frameWhoseWallComesFirstIsPasted() throws IOException {
        world.getBlockAt(0, 64, 1).setType(Material.AIR);
        world.getBlockAt(0, 64, 0).setType(Material.STONE);
        ItemFrame frame = (ItemFrame) world.spawnEntity(new Location(world, 0.5, 64.5, 1.03), EntityType.ITEM_FRAME);
        assertEquals(BlockFace.SOUTH, frame.getFacing(), "precondition: frame hangs on the wall north of it");
        write();

        List<ItemFrame> pasted = paste();

        assertEquals(1, pasted.size());
        assertEquals(BlockFace.SOUTH, pasted.get(0).getFacing());
        assertTrue(EntityTestWorld.wasSupportedWhenHung(pasted.get(0)), "frame spawned before its wall was placed");
    }

    @Test
    void frameHangingOnABlockOutsideTheStructureIsPasted() throws IOException {
        Cache.getSelections(player).setPosition2(new Position(0, 64, 0, "world"));
        spawnFrame(EntityType.ITEM_FRAME);
        write();
        world.getBlockAt(100, 64, 101).setType(Material.STONE);

        List<ItemFrame> pasted = paste();

        assertEquals(1, pasted.size());
        assertEquals(BlockFace.NORTH, pasted.get(0).getFacing());
        assertTrue(EntityTestWorld.wasSupportedWhenHung(pasted.get(0)), "frame spawned without the world wall");
    }

    @Test
    void pasteFinishesWhenAFrameSpawnedAtTheEndFails() throws IOException {
        spawnFrame(EntityType.ITEM_FRAME);
        write();
        // an unreadable wall block: the frame never sees its wall placed and is spawned when the paste finishes
        File file = new File(plugin.getSavesFolder(), "frame" + Structra.FILE_EXTENSION);
        ObjectNode root = (ObjectNode) JsonHelper.OBJECT_MAPPER.readTree(file);
        int stoneId = root.path("Palette").path("minecraft:stone").asInt(-1);
        assertNotEquals(-1, stoneId, "palette: " + root.path("Palette"));
        com.fasterxml.jackson.databind.node.ArrayNode blockData = (com.fasterxml.jackson.databind.node.ArrayNode) root.get("BlockData");
        for (int i = 0; i < blockData.size(); i++) {
            if (blockData.get(i).asInt() == stoneId) blockData.set(i, "broken");
        }
        JsonHelper.writeAtomically(file, root);
        ((EntityTestWorld) world).failOn = EntityType.ITEM_FRAME;

        List<ItemFrame> pasted = paste();

        assertTrue(pasteFinished());
        assertEquals(List.of(), pasted);
    }

    @Test
    void frameIsSpawnedInTheBatchOfItsWallNotAfterThePaste() throws IOException {
        spawnFrame(EntityType.ITEM_FRAME);
        write();
        drainMessages();
        messages.clear();
        player.teleport(new Location(world, 100, 64, 100));

        player.performCommand("structra paste frame -b 1 --skipHistory");
        Ticks.runUntil(server, () -> !pastedFrames().isEmpty());

        assertFalse(pasteFinished(), "frame was spawned only when the paste finished");
        assertTrue(EntityTestWorld.wasSupportedWhenHung(pastedFrames().get(0)), "frame spawned before its wall was placed");
        Ticks.runUntil(server, this::pasteFinished);
        assertEquals(1, pastedFrames().size());
    }

    @Test
    void facingIsRestoredWhenSeveralFacesAreFree() throws IOException {
        // walls south and east of the frame; it hangs on the east one, facing west.
        // Spawning picks the first free face (north), so only a saved facing gives west back.
        world.getBlockAt(1, 64, 0).setType(Material.STONE);
        ItemFrame frame = (ItemFrame) world.spawnEntity(new Location(world, 0.97, 64.5, 0.5), EntityType.ITEM_FRAME);
        frame.setFacingDirection(BlockFace.WEST, true);
        write();

        List<ItemFrame> pasted = paste();

        assertEquals(1, pasted.size());
        assertEquals(BlockFace.WEST, pasted.get(0).getFacing());
        assertTrue(EntityTestWorld.wasSupportedWhenHung(pasted.get(0)), "frame spawned before its wall was placed");
    }

    @Test
    void handlerRestoresTheSavedFacing() {
        // handler alone, walls already there: south and east of (0, 64, 0)
        world.getBlockAt(1, 64, 0).setType(Material.STONE);
        ItemFrame original = (ItemFrame) world.spawnEntity(new Location(world, 0.97, 64.5, 0.5), EntityType.ITEM_FRAME);
        original.setFacingDirection(BlockFace.WEST, true);
        IEntityHandler<Entity> handler = EntityService.getHandler(EntityType.ITEM_FRAME);
        assertNotNull(handler);
        ObjectNode node = JsonHelper.OBJECT_MAPPER.createObjectNode();
        handler.save(original, node);
        original.remove();

        ItemFrame loaded = (ItemFrame) handler.spawnAndLoad(new Location(world, 0.97, 64.5, 0.5), node);

        assertNotNull(loaded);
        assertEquals(BlockFace.WEST, loaded.getFacing(), "saved: " + node);
    }

    @Test
    void glowItemFrameSavesTheItemFrameFields() throws IOException {
        ItemFrame frame = spawnFrame(EntityType.GLOW_ITEM_FRAME);
        frame.setRotation(Rotation.CLOCKWISE);
        frame.setFixed(true);

        JsonNode saved = savedFrame(write());

        assertEquals("GLOW_ITEM_FRAME", saved.path("Type").asText());
        assertEquals("CLOCKWISE", saved.path("Rotation").asText(), "saved: " + saved);
        assertTrue(saved.path("Fixed").asBoolean(), "saved: " + saved);
    }

    @Test
    void glowItemFrameIsPastedAsGlowItemFrame() throws IOException {
        spawnFrame(EntityType.GLOW_ITEM_FRAME);
        assertEquals("GLOW_ITEM_FRAME", savedFrame(write()).path("Type").asText());

        List<ItemFrame> pasted = paste();

        assertEquals(1, pasted.size());
        assertEquals(EntityType.GLOW_ITEM_FRAME, pasted.get(0).getType());
        assertTrue(EntityTestWorld.wasSupportedWhenHung(pasted.get(0)), "frame spawned before its wall was placed");
    }
}
