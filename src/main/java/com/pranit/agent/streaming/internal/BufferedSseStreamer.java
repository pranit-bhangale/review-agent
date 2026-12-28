package com.pranit.agent.streaming.internal;

import com.pranit.agent.streaming.api.SseStreamer;
import com.pranit.agent.streaming.api.StreamHandle;
import com.pranit.agent.streaming.exception.StreamCapacityException;
import com.pranit.agent.streaming.model.SseProperties;
import com.pranit.agent.streaming.model.StreamState;
import io.spring.streamsource.Source;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * In-app buffered-only SSE engine backed by {@link CompletableFuture} producer and consumer
 * tasks running on the shared virtual-thread {@link ExecutorService}.
 *
 * <p>Strictly 4 lifecycle states: {@link StreamState#START}, {@link StreamState#RUNNING},
 * {@link StreamState#STOP}, and {@link StreamState#CANCELED} (no pause/resume).
 */
@Service
public class BufferedSseStreamer implements SseStreamer {

    private static final System.Logger LOG = System.getLogger(BufferedSseStreamer.class.getName());
    private static final Object DONE = new Object();
    private static final long OFFER_POLL_MILLIS = 200L;

    private final SseProperties properties;
    private final ExecutorService virtualExecutor;
    private final Semaphore permits;
    private final Map<String, StreamHandle> activeStreams = new ConcurrentHashMap<>();
    private final AtomicBoolean shuttingDown = new AtomicBoolean();

    public BufferedSseStreamer(
            SseProperties properties,
            @Qualifier("virtualThreadExecutor") ExecutorService virtualExecutor
    ) {
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.virtualExecutor = Objects.requireNonNull(virtualExecutor, "virtualExecutor must not be null");
        this.permits = new Semaphore(properties.maxStreams());
    }

    @Override
    public <T> SseEmitter stream(
            String streamId, Callable<? extends Source<T>> sourceOpener,
            Function<? super T, SseEmitter.SseEventBuilder> eventMapper
    ) {
        Objects.requireNonNull(streamId, "streamId must not be null");
        Objects.requireNonNull(sourceOpener, "sourceOpener must not be null");
        Objects.requireNonNull(eventMapper, "eventMapper must not be null");
        if (shuttingDown.get()) {
            throw new StreamCapacityException("SSE streamer is shutting down");
        }
        if (!permits.tryAcquire()) {
            throw new StreamCapacityException("Max concurrent SSE streams reached (" + properties.maxStreams() + ")");
        }
        SseEmitter emitter = new SseEmitter(properties.emitterTimeout().toMillis());
        BlockingQueue<Object> buffer = new ArrayBlockingQueue<>(properties.queueCapacity());
        AtomicReference<StreamState> state = new AtomicReference<>(StreamState.START);
        AtomicBoolean released = new AtomicBoolean();
        AtomicReference<CompletableFuture<Void>> producerRef = new AtomicReference<>();
        AtomicReference<CompletableFuture<Void>> consumerRef = new AtomicReference<>();
        Runnable releaseOnce = () -> {
            activeStreams.remove(streamId);
            buffer.clear();
            if (released.compareAndSet(false, true)) permits.release();
        };
        Runnable terminate = () -> {
            CompletableFuture<Void> p = producerRef.get();
            if (p != null) p.cancel(true);
            CompletableFuture<Void> c = consumerRef.get();
            if (c != null) c.cancel(true);
            buffer.clear();
        };
        StreamHandle handle = new StreamHandle() {
            @Override
            public String streamId() {
                return streamId;
            }

            @Override
            public StreamState state() {
                return state.get();
            }

            @Override
            public boolean start() {
                if (!state.compareAndSet(StreamState.START, StreamState.RUNNING)) return false;
                CompletableFuture<Void> producerFuture = CompletableFuture.runAsync(
                        () -> runProducer(streamId, sourceOpener, eventMapper, buffer, state), virtualExecutor
                );
                producerRef.set(producerFuture);
                long heartbeatMs = properties.heartbeatInterval().toMillis();
                CompletableFuture<Void> consumerFuture = CompletableFuture.runAsync(
                        () -> runConsumer(emitter, buffer, state, heartbeatMs), virtualExecutor
                );
                consumerRef.set(consumerFuture);
                CompletableFuture
                        .allOf(producerFuture, consumerFuture)
                        .whenComplete((ignored, _) -> releaseOnce.run());
                return true;
            }

            @Override
            public boolean stop() {
                StreamState prev = state.get();
                if (prev == StreamState.STOP || prev == StreamState.CANCELED) return false;
                if (state.compareAndSet(prev, StreamState.STOP)) {
                    terminate.run();
                    emitter.complete();
                    releaseOnce.run();
                    return true;
                }
                return false;
            }

            @Override
            public boolean cancel() {
                StreamState prev = state.get();
                if (prev == StreamState.STOP || prev == StreamState.CANCELED) return false;
                if (state.compareAndSet(prev, StreamState.CANCELED)) {
                    terminate.run();
                    emitter.complete();
                    releaseOnce.run();
                    return true;
                }
                return false;
            }
        };
        activeStreams.put(streamId, handle);
        emitter.onCompletion(handle::stop);
        emitter.onTimeout(handle::stop);
        emitter.onError(_ -> handle.cancel());
        handle.start();
        return emitter;
    }

    @Override
    public Optional<StreamState> stateOf(String streamId) {
        StreamHandle handle = activeStreams.get(streamId);
        return handle == null ? Optional.empty() : Optional.of(handle.state());
    }

    @Override
    public boolean stop(String streamId) {
        StreamHandle handle = activeStreams.get(streamId);
        return handle != null && handle.stop();
    }

    @Override
    public boolean cancel(String streamId) {
        StreamHandle handle = activeStreams.get(streamId);
        return handle != null && handle.cancel();
    }

    private <T> void runProducer(
            String streamId, Callable<? extends Source<T>> sourceOpener,
            Function<? super T, SseEmitter.SseEventBuilder> eventMapper,
            BlockingQueue<Object> buffer, AtomicReference<StreamState> state
    ) {
        try (Source<T> source = Objects.requireNonNull(sourceOpener.call(), "sourceOpener returned null")) {
            while (isRunning(state) && source.receiveNext()) {
                T item = source.next();
                SseEmitter.SseEventBuilder event = eventMapper.apply(item);
                if (event != null && !enqueueWithBackpressure(buffer, event, state)) return;
            }
            if (isRunning(state)) enqueueWithBackpressure(buffer, DONE, state);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Throwable ex) {
            if (isRunning(state)) enqueueError(streamId, buffer, ex, state);
        }
    }

    private void runConsumer(
            SseEmitter emitter, BlockingQueue<Object> buffer,
            AtomicReference<StreamState> state, long heartbeatMs
    ) {
        try {
            while (isRunning(state)) {
                Object next = buffer.poll(heartbeatMs, TimeUnit.MILLISECONDS);
                if (next == null) {
                    emitter.send(SseEmitter.event().comment("hb"));
                    continue;
                }
                if (next == DONE) {
                    state.compareAndSet(StreamState.RUNNING, StreamState.STOP);
                    emitter.send(SseEmitter.event().name(properties.doneEventName()).data("completed"));
                    emitter.complete();
                    return;
                }
                if (next instanceof Throwable failure) {
                    state.compareAndSet(StreamState.RUNNING, StreamState.CANCELED);
                    String msg = failure.getMessage();
                    emitter.send(SseEmitter.event()
                            .name(properties.errorEventName())
                            .data(msg == null || msg.isBlank() ? failure.getClass().getSimpleName() : msg));
                    emitter.completeWithError(failure);
                    return;
                }
                emitter.send((SseEmitter.SseEventBuilder) next);
            }
        } catch (IOException | InterruptedException ex) {
            state.compareAndSet(StreamState.RUNNING, StreamState.CANCELED);
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            emitter.completeWithError(ex);
        }
    }

    private static boolean isRunning(AtomicReference<StreamState> state) {
        return state.get() == StreamState.RUNNING;
    }

    private boolean enqueueWithBackpressure(
            BlockingQueue<Object> buffer, Object item, AtomicReference<StreamState> state
    ) throws InterruptedException {
        while (isRunning(state)) {
            if (buffer.offer(item, OFFER_POLL_MILLIS, TimeUnit.MILLISECONDS)) return true;
        }
        return false;
    }

    private void enqueueError(
            String streamId, BlockingQueue<Object> buffer,
            Throwable failure, AtomicReference<StreamState> state
    ) {
        if (buffer.offer(failure)) return;
        buffer.clear();
        if (!buffer.offer(failure)) {
            state.compareAndSet(StreamState.RUNNING, StreamState.CANCELED);
            LOG.log(System.Logger.Level.WARNING, "Unable to enqueue SSE error for streamId=" + streamId, failure);
        }
    }

    @PreDestroy
    public void shutdown() {
        shuttingDown.set(true);
        for (StreamHandle handle : activeStreams.values()) handle.stop();
        activeStreams.clear();
    }
}
