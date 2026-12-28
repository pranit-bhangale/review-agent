package com.pranit.agent.streaming.api;

import com.pranit.agent.streaming.model.StreamState;
import io.spring.streamsource.Source;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Function;

/**
 * Buffered-only SSE streaming contract backed by {@link java.util.concurrent.CompletableFuture}
 * producer and consumer tasks running on virtual threads.
 */
public interface SseStreamer {

    <T> SseEmitter stream(
            String streamId, Callable<? extends Source<T>> sourceOpener,
            Function<? super T, SseEmitter.SseEventBuilder> eventMapper
    );

    Optional<StreamState> stateOf(String streamId);

    boolean stop(String streamId);

    boolean cancel(String streamId);
}
