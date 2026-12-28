package com.pranit.agent.streaming.api;

import io.spring.streamsource.AbstractSource;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bounded queue-backed {@link io.spring.streamsource.Source} allowing any producer
 * (such as a GraphAgent run) to push buffered events to the virtual-thread SSE consumer.
 *
 * <p>Thread-safe, bounded, and leak-free: {@link #finish()} never drops the terminal signal,
 * and {@link #handleClose(Throwable)} immediately releases buffered event references.
 */
public final class EventSource<T> extends AbstractSource<T> {

    private static final Object END_SIGNAL = new Object();

    private final BlockingQueue<Object> queue;
    private final AtomicBoolean closed = new AtomicBoolean();

    public EventSource(int capacity) {
        this.queue = new ArrayBlockingQueue<>(Math.max(1, capacity));
    }

    public boolean publish(@Nullable T event) {
        if (closed.get() || event == null) return false;
        try {
            return queue.offer(event, 5, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public void finish() {
        if (closed.compareAndSet(false, true)) {
            while (!queue.offer(END_SIGNAL)) {
                if (queue.poll() == null) break;
            }
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    protected @Nullable T receiveItem() throws InterruptedException {
        Object next = queue.take();
        if (next == END_SIGNAL) return null;
        return (T) next;
    }

    @Override
    protected void handleClose(@Nullable Throwable failure) {
        closed.set(true);
        queue.clear();
    }
}
