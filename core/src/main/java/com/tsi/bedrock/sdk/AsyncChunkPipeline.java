package com.tsi.bedrock.sdk;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded worker pipeline for chunk terrain generation.
 *
 * Workers only build CPU-side Chunk data. The render/game thread drains completed
 * results and installs them into ChunkManager, so no OpenGL work is done off-thread.
 */
public final class AsyncChunkPipeline implements AutoCloseable {
    private static final AtomicInteger THREAD_IDS = new AtomicInteger();

    private static final class Result {
        final ChunkSystems.ChunkPos position;
        final ChunkSystems.Chunk chunk;
        final Throwable failure;

        Result(ChunkSystems.ChunkPos position, ChunkSystems.Chunk chunk, Throwable failure) {
            this.position = position;
            this.chunk = chunk;
            this.failure = failure;
        }
    }

    private final ChunkSystems.Generator generator;
    private final ChunkSystems.ChunkManager manager;
    private final int loadRadius;
    private final ExecutorService workers;
    private final Set<ChunkSystems.ChunkPos> inFlight = ConcurrentHashMap.newKeySet();
    private final Set<ChunkSystems.ChunkPos> desired = new HashSet<>();
    private final ConcurrentLinkedQueue<Result> completed = new ConcurrentLinkedQueue<>();
    private volatile boolean closed;
    private volatile String lastFailure;

    public AsyncChunkPipeline(ChunkSystems.Generator generator,
                              ChunkSystems.ChunkManager manager,
                              int loadRadius, int workerCount) {
        if (generator == null || manager == null || loadRadius < 1 || loadRadius > 8
                || workerCount < 1 || workerCount > 4) {
            throw new IllegalArgumentException("Chunk pipeline configuration is invalid.");
        }
        this.generator = generator;
        this.manager = manager;
        this.loadRadius = loadRadius;
        ThreadFactory factory = task -> {
            Thread thread = new Thread(task,
                    "tsi-chunk-generator-" + THREAD_IDS.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        workers = Executors.newFixedThreadPool(workerCount, factory);
    }

    /**
     * Updates the desired square around the player, evicts distant loaded chunks,
     * schedules missing chunks, and installs any finished chunks up to the budget.
     */
    public synchronized int updateAround(int blockX, int blockZ, int installBudget) {
        ensureOpen();
        if (installBudget < 0 || installBudget > 256) {
            throw new IllegalArgumentException("Chunk install budget is invalid.");
        }
        desired.clear();
        ChunkSystems.ChunkPos center = ChunkSystems.ChunkPos.fromBlock(blockX, blockZ);
        manager.unloadOutside(blockX, blockZ, 1);
        for (int dx = -loadRadius; dx <= loadRadius; dx++) {
            for (int dz = -loadRadius; dz <= loadRadius; dz++) {
                ChunkSystems.ChunkPos position =
                        new ChunkSystems.ChunkPos(center.x + dx, center.z + dz);
                desired.add(position);
                schedule(position);
            }
        }
        return drainCompleted(installBudget);
    }

    /** Schedules a raycast or neighboring chunk without blocking the calling thread. */
    public synchronized boolean requestChunk(ChunkSystems.ChunkPos position) {
        ensureOpen();
        if (position == null) throw new IllegalArgumentException("Chunk position is required.");
        desired.add(position);
        return schedule(position);
    }

    private boolean schedule(ChunkSystems.ChunkPos position) {
        if (manager.isChunkLoaded(position) || !inFlight.add(position)) return false;
        try {
            workers.execute(() -> {
                try {
                    ChunkSystems.Chunk chunk = generator.generate(position);
                    completed.add(new Result(position, chunk, null));
                } catch (Throwable error) {
                    completed.add(new Result(position, null, error));
                }
            });
            return true;
        } catch (RuntimeException rejected) {
            inFlight.remove(position);
            lastFailure = rejected.toString();
            return false;
        }
    }

    /** Installs completed terrain; call on the game/render thread. */
    public synchronized int drainCompleted(int budget) {
        ensureOpen();
        if (budget < 0 || budget > 256) {
            throw new IllegalArgumentException("Chunk install budget is invalid.");
        }
        int installed = 0;
        for (int count = 0; count < budget; count++) {
            Result result = completed.poll();
            if (result == null) break;
            inFlight.remove(result.position);
            if (result.failure != null) {
                lastFailure = result.position + ": " + result.failure;
                continue;
            }
            if (desired.contains(result.position) && !manager.isChunkLoaded(result.position)) {
                if (manager.installGenerated(result.chunk)) installed++;
            }
        }
        return installed;
    }

    public int getPendingCount() { return inFlight.size(); }
    public int getCompletedCount() { return completed.size(); }
    public String getLastFailure() { return lastFailure; }

    /** Wait helper for deterministic tests and command-line tools, never call from render. */
    public boolean awaitChunk(ChunkSystems.ChunkPos position, long timeoutMillis)
            throws InterruptedException {
        ensureOpen();
        if (position == null || timeoutMillis < 0L) {
            throw new IllegalArgumentException("Await arguments are invalid.");
        }
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (System.nanoTime() < deadline) {
            drainCompleted(32);
            if (manager.isChunkLoaded(position)) return true;
            if (!inFlight.contains(position) && !completed.isEmpty()) drainCompleted(32);
            Thread.sleep(2L);
        }
        drainCompleted(32);
        return manager.isChunkLoaded(position);
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("Chunk generation pipeline is closed.");
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        workers.shutdownNow();
        completed.clear();
        desired.clear();
        inFlight.clear();
    }
}
