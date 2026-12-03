package com.desoi.structra.testutil;

import org.mockbukkit.mockbukkit.ServerMock;

import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ticks a MockBukkit server until a condition holds.
 * <p>
 * Does not use {@code BukkitSchedulerMock#waitAsyncTasksFinished()}: it cancels every repeating task, so a paste
 * timer started from a scheduled task (paste after the history save) would be cancelled before its first run.
 * Async tasks run in MockBukkit's pool on their own; a short sleep between ticks gives them time to finish.
 */
public final class Ticks {

    private static final long TIMEOUT_MS = 10_000;

    private Ticks() {
    }

    public static void runUntil(ServerMock server, BooleanSupplier done) {
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        while (!done.getAsBoolean() && System.currentTimeMillis() < deadline) {
            server.getScheduler().performOneTick();
            if (done.getAsBoolean()) break;
            try {
                Thread.sleep(2);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        assertTrue(done.getAsBoolean(), "task did not finish within " + TIMEOUT_MS + " ms");
    }
}
