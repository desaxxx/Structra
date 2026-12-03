package com.desoi.structra.task;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class RunningTasksTest {

    private ServerMock server;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        RunningTasks.clear();
    }

    @AfterEach
    void tearDown() {
        RunningTasks.clear();
        MockBukkit.unmock();
    }

    @Test
    void idsCountUpAndListOldestFirst() {
        RunningTask first = RunningTasks.start(RunningTask.Kind.WRITE, "a", server.getConsoleSender());
        RunningTask second = RunningTasks.start(RunningTask.Kind.PASTE, "b", server.getConsoleSender());
        assertEquals(1, first.getId());
        assertEquals(2, second.getId());
        assertEquals(List.of(first, second), RunningTasks.all());
        assertSame(second, RunningTasks.get(2));
    }

    @Test
    void finishRemovesTheTask() {
        RunningTask task = RunningTasks.start(RunningTask.Kind.WRITE, "a", server.getConsoleSender());
        task.setTerminator(() -> {});
        RunningTasks.finish(task);
        assertNull(RunningTasks.get(task.getId()));
        assertFalse(task.isTerminable());
    }

    @Test
    void terminateRunsTheTerminatorOnceAndRemovesTheTask() {
        AtomicInteger runs = new AtomicInteger();
        RunningTask task = RunningTasks.start(RunningTask.Kind.WRITE, "a", server.getConsoleSender());
        task.setTerminator(runs::incrementAndGet);

        assertTrue(RunningTasks.terminate(task));
        assertFalse(RunningTasks.terminate(task));
        assertEquals(1, runs.get());
        assertTrue(RunningTasks.all().isEmpty());
    }

    @Test
    void taskWithoutTerminatorIsNotTerminated() {
        RunningTask task = RunningTasks.start(RunningTask.Kind.WRITE, "a", server.getConsoleSender());
        assertFalse(RunningTasks.terminate(task));
        assertSame(task, RunningTasks.get(task.getId()));
    }

    @Test
    void playersOwnTheirTasksByUuid() {
        PlayerMock owner = server.addPlayer();
        PlayerMock other = server.addPlayer();
        RunningTask task = RunningTasks.start(RunningTask.Kind.PASTE, "a", owner);

        assertTrue(task.isOwnedBy(owner));
        assertFalse(task.isOwnedBy(other));
        assertFalse(task.isOwnedBy(server.getConsoleSender()));
        assertEquals(owner.getName(), task.getOwnerName());
    }

    @Test
    void consoleOwnsItsTasks() {
        RunningTask task = RunningTasks.start(RunningTask.Kind.UNDO, "a", server.getConsoleSender());
        assertTrue(task.isOwnedBy(server.getConsoleSender()));
        assertFalse(task.isOwnedBy(server.addPlayer()));
    }

    @Test
    void clearResetsTheIds() {
        RunningTasks.start(RunningTask.Kind.WRITE, "a", server.getConsoleSender());
        RunningTasks.clear();
        assertTrue(RunningTasks.all().isEmpty());
        assertEquals(1, RunningTasks.start(RunningTask.Kind.WRITE, "b", server.getConsoleSender()).getId());
    }
}
