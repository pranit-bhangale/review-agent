package com.pranit.agent.agent.internal.advisor;

import com.pranit.agent.shared.model.ReviewStreamEvent;
import com.pranit.agent.shared.model.RunId;
import com.pranit.agent.shared.model.StageType;
import com.pranit.agent.shared.model.ToolCallEvent;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Per-request Spring AI advisor observing intermediate tool invocations and completions
 * inside the tool-calling loop. Translates raw internal tool names into human-readable
 * display names and bounds {@code responsePreview} so SSE streams stay lean and leak-free.
 */
@Slf4j
public class ToolCallAdvisor implements CallAdvisor, StreamAdvisor {

    public static final int ORDER = ToolCallingAdvisor.DEFAULT_ORDER + 100;
    private static final int MAX_PREVIEW_CHARS = 240;

    private final Consumer<ToolCallEvent> listener;
    private final Function<String, String> displayNameResolver;
    private final Set<String> started = ConcurrentHashMap.newKeySet();
    private final Set<String> completed = ConcurrentHashMap.newKeySet();

    public ToolCallAdvisor(final Consumer<ToolCallEvent> listener) {
        this(listener, Function.identity());
    }

    public ToolCallAdvisor(Consumer<ToolCallEvent> listener, Function<String, String> displayNameResolver) {
        this.listener = Objects.requireNonNull(listener, "listener must not be null");
        this.displayNameResolver = Objects.requireNonNull(displayNameResolver, "displayNameResolver must not be null");
    }

    public static ToolCallAdvisor forStage(
            final RunId runId, final StageType stage,
            @Nullable final Consumer<ReviewStreamEvent> eventSink,
            final Function<String, String> displayNameResolver
    ) {
        Objects.requireNonNull(runId, "runId must not be null");
        Objects.requireNonNull(stage, "stage must not be null");
        return new ToolCallAdvisor(event -> {
            if (eventSink != null) {
                eventSink.accept(ReviewStreamEvent.builder()
                        .runId(runId)
                        .type(ReviewStreamEvent.EventType.TOOL_CALL)
                        .stage(stage)
                        .message(event.name() + " (" + event.phase() + ")")
                        .data(event)
                        .build());
            }
        }, displayNameResolver
        );
    }

    @Override
    public @NonNull ChatClientResponse adviseCall(@NonNull final ChatClientRequest request, @NonNull final CallAdvisorChain chain) {
        emitCompletions(request);
        final ChatClientResponse response = chain.nextCall(request);
        emitStarts(response);
        return response;
    }

    private void emitCompletions(final ChatClientRequest request) {
        request.prompt()
                .getInstructions()
                .stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(ToolResponseMessage.class::cast)
                .flatMap(message -> message.getResponses().stream())
                .filter(response -> {
                    final String id = resolveId(response.id(), response.name());
                    return (started.contains(id)
                            || started.contains(response.name())
                            || started.isEmpty())
                            && completed.add(id);
                })
                .forEach(response -> {
                    final String rawName = response.name();
                    final String id = resolveId(response.id(), rawName);
                    final String displayName = displayNameResolver.apply(rawName);
                    final String responseData = response.responseData();
                    final int payloadChars = responseData.length();
                    log.info("[REVIEW-AGENT] [TOOL-COMPLETED] tool={}, displayName={}, payloadChars={}",
                            rawName, displayName, payloadChars);
                    listener.accept(ToolCallEvent.builder()
                            .id(id)
                            .name(displayName)
                            .phase(ToolCallEvent.Phase.COMPLETED)
                            .payloadChars(payloadChars)
                            .responsePreview(truncate(responseData))
                            .build());
                });
    }

    private void emitStarts(final ChatClientResponse response) {
        final ChatResponse chatResponse = response.chatResponse();
        if (chatResponse == null) return;
        chatResponse.getResults()
                .stream()
                .flatMap(generation -> generation.getOutput().getToolCalls().stream())
                .filter(toolCall -> StringUtils.hasText(toolCall.name()))
                .filter(toolCall -> started.add(resolveId(toolCall.id(), toolCall.name())))
                .forEach(toolCall -> {
                    final String rawName = toolCall.name();
                    final String id = resolveId(toolCall.id(), rawName);
                    final String displayName = displayNameResolver.apply(rawName);
                    log.info("[REVIEW-AGENT] [TOOL-STARTED] tool={}, displayName={}", rawName, displayName);
                    listener.accept(ToolCallEvent.builder()
                            .id(id)
                            .name(displayName)
                            .phase(ToolCallEvent.Phase.STARTED)
                            .payloadChars(0)
                            .build());
                });
    }

    private static String resolveId(@Nullable final String id, final String name) {
        return StringUtils.hasText(id) ? id : name;
    }

    private static @Nullable String truncate(@Nullable final String value) {
        if (value == null || value.isEmpty()) return null;
        return value.length() <= MAX_PREVIEW_CHARS ? value : value.substring(0, MAX_PREVIEW_CHARS) + "...";
    }

    @Override
    public @NonNull Flux<ChatClientResponse> adviseStream(@NonNull final ChatClientRequest request, @NonNull final StreamAdvisorChain chain) {
        emitCompletions(request);
        return chain.nextStream(request).doOnNext(this::emitStarts);
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public @NonNull String getName() {
        return getClass().getSimpleName();
    }
}
