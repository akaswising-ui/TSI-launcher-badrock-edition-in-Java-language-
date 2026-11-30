package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded worker pool for deterministic CPU-only chunk generation.
 *
 * Worker threads produce Chunk data only. Callers drain completed chunks and
 * install them on the game thread, where renderer/GPU objects may be created.
 */
public final class ChunkGenerationService implements AutoCloseable {
    private final ThreadPoolExecutor workers;
    private final Set<ChunkSystems.ChunkPos> pending = ConcurrentHashMap.newKeySet();
    private final ConcurrentLinkedQueue<ChunkSystems.Chunk> completed =
            new ConcurrentLinkedQueue<>();
    private final AtomicInteger completedCount = new AtomicInteger();
    private final int maxCompleted;
    private volatile boolean closed;

    public ChunkGenerationService(int workerCount, int queueCapacity) {
        if (workerCount < 1 || workerCount > 8 || queueCapacity < workerCount) {
            throw new IllegalArgumentException("Chunk workers must be 1..8 and queue capacity must cover them.");
        }
        this.maxCompleted = queueCapacity;
        AtomicInteger threadNumber = new AtomicInteger();
        ThreadFactory factory = task -> {
            Thread thread = new Thread(task,
                    "tsi-chunk-generator-" + threadNumber.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        workers = new ThreadPoolExecutor(workerCount, workerCount, 0L,
                TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(queueCapacity),
                factory, new ThreadPoolExecutor.AbortPolicy());
    }

    /**
     * Schedules a chunk exactly once while its request is pending.
     * Returns false if already loaded/pending, closed, or the bounded queue is full.
     */
    public boolean request(ChunkSystems.Generator generator,
                           ChunkSystems.ChunkPos position) {
        if (generator == null || position == null || closed) return false;
        if (!pending.add(position)) return false;
        try {
            workers.execute(() -> {
                try {
                    if (!closed) {
                        ChunkSystems.Chunk generated = generator.generate(position);
                        synchronized (completed) {
                            if (!closed && completedCount.get() < maxCompleted) {
                                completedCount.incrementAndGet();
                                completed.offer(generated);
                            }
                        }
                    }
                } finally {
                    pending.remove(position);
                }
            });
            return true;
        } catch (RejectedExecutionException rejected) {
            pending.remove(position);
            return false;
        }
    }

    /** Returns all finished chunks; intended to be called on the game/render thread. */
    public List<ChunkSystems.Chunk> drainCompleted() {
        if (closed) return Collections.emptyList();
        List<ChunkSystems.Chunk> result = new ArrayList<>();
        ChunkSystems.Chunk chunk;
        synchronized (completed) {
            while ((chunk = completed.poll()) != null) {
                completedCount.decrementAndGet();
                result.add(chunk);
            }
        }
        return result;
    }

    public boolean isPending(ChunkSystems.ChunkPos position) {
        return position != null && pending.contains(position);
    }

    public int getPendingCount() {
        return pending.size();
    }

    public int getQueuedTaskCount() {
        return workers.getQueue().size();
    }

    @Override public void close() {
        synchronized (completed) {
            if (closed) return;
            closed = true;
            completed.clear();
            completedCount.set(0);
        }
        workers.shutdownNow();
        pending.clear();
    }
}
