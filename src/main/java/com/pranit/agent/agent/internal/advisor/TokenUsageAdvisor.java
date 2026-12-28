package com.pranit.agent.agent.internal.advisor;

import com.pranit.agent.shared.model.ReviewStreamEvent;
import com.pranit.agent.shared.model.RunId;
import com.pranit.agent.shared.model.StageType;
import com.pranit.agent.shared.model.TokenUsage;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Per-request Spring AI advisor capturing exact prompt, completion, and total token usage
 * from every LLM response (including intermediate tool-calling turns) and publishing
 * cumulative {@link TokenUsage} events over the buffered SSE stream.
 */
public class TokenUsageAdvisor implements CallAdvisor {

    public static final int ORDER = ToolCallingAdvisor.DEFAULT_ORDER + 110;

    private final RunId runId;
    private final StageType stage;
    private final @Nullable Consumer<ReviewStreamEvent> eventSink;
    private final AtomicReference<TokenUsage> cumulative = new AtomicReference<>(TokenUsage.zero());

    public TokenUsageAdvisor(RunId runId, StageType stage, @Nullable Consumer<ReviewStreamEvent> eventSink) {
        this.runId = Objects.requireNonNull(runId, "runId must not be null");
        this.stage = Objects.requireNonNull(stage, "stage must not be null");
        this.eventSink = eventSink;
    }

    public static TokenUsageAdvisor forStage(RunId runId, StageType stage, @Nullable Consumer<ReviewStreamEvent> eventSink) {
        return new TokenUsageAdvisor(runId, stage, eventSink);
    }

    @Override
    public @NonNull ChatClientResponse adviseCall(@NonNull ChatClientRequest request, @NonNull CallAdvisorChain chain) {
        ChatClientResponse response = chain.nextCall(request);
        ChatResponse chatResponse = response.chatResponse();
        if (chatResponse == null) return response;
        Usage usage = chatResponse.getMetadata().getUsage();
        long prompt = usage.getPromptTokens().longValue();
        long completion = usage.getCompletionTokens().longValue();
        long total = usage.getTotalTokens().longValue();
        if (prompt == 0L && completion == 0L && total == 0L) return response;
        TokenUsage delta = TokenUsage.builder()
                .promptTokens(prompt)
                .completionTokens(completion)
                .totalTokens(total)
                .build();
        TokenUsage updated = cumulative.updateAndGet(current -> current.plus(delta));
        if (eventSink != null) {
            eventSink.accept(ReviewStreamEvent.builder()
                    .runId(runId)
                    .type(ReviewStreamEvent.EventType.TOKEN_USAGE)
                    .stage(stage)
                    .message("Token usage updated: " + updated.totalTokens() + " total")
                    .data(delta)
                    .build());
        }
        return response;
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
