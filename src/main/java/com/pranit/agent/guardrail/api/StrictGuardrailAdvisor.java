package com.pranit.agent.guardrail.api;

import com.pranit.agent.guardrail.exception.GuardrailViolationException;
import com.pranit.agent.guardrail.model.GuardrailProperties;
import com.pranit.agent.guardrail.model.GuardrailResult;
import com.pranit.agent.guardrail.model.ValidationPhase;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.Generation;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Strict fail-closed Spring AI Advisor executing input and output guardrails.
 * Runs at {@link Ordered#HIGHEST_PRECEDENCE} so blocked requests never invoke the model.
 * Throws {@link GuardrailViolationException} on any violation with zero fallback responses.
 */
@Slf4j
@Component
public class StrictGuardrailAdvisor implements CallAdvisor, StreamAdvisor, Ordered {

    private final GuardrailService guardrailService;
    private final GuardrailProperties properties;

    public StrictGuardrailAdvisor(GuardrailService guardrailService, GuardrailProperties properties) {
        this.guardrailService = Objects.requireNonNull(guardrailService, "guardrailService must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
    }

    @Override
    public @NonNull ChatClientResponse adviseCall(@NonNull ChatClientRequest request, @NonNull CallAdvisorChain chain) {
        if (!properties.enabled()) {
            return chain.nextCall(request);
        }
        String input = extractPromptText(request);
        GuardrailResult inputResult = guardrailService.evaluate(input, ValidationPhase.INPUT);
        if (!inputResult.valid()) {
            log.warn("[GUARDRAIL] [INPUT-BLOCKED] {}", inputResult.getFirstViolationMessage());
            throw new GuardrailViolationException(
                    ValidationPhase.INPUT, inputResult.violations(), inputResult.getFirstViolationMessage()
            );
        }

        ChatClientResponse response = chain.nextCall(request);

        String outputText = extractResponseText(response);
        GuardrailResult outputResult = guardrailService.evaluate(outputText, ValidationPhase.OUTPUT);
        if (!outputResult.valid()) {
            log.warn("[GUARDRAIL] [OUTPUT-BLOCKED] {}", outputResult.getFirstViolationMessage());
            throw new GuardrailViolationException(
                    ValidationPhase.OUTPUT, outputResult.violations(), outputResult.getFirstViolationMessage()
            );
        }
        return response;
    }

    @Override
    public @NonNull Flux<ChatClientResponse> adviseStream(@NonNull ChatClientRequest request, @NonNull StreamAdvisorChain chain) {
        if (!properties.enabled()) {
            return chain.nextStream(request);
        }
        String input = extractPromptText(request);
        GuardrailResult inputResult = guardrailService.evaluate(input, ValidationPhase.INPUT);
        if (!inputResult.valid()) {
            log.warn("[GUARDRAIL] [INPUT-BLOCKED] Pre-stream: {}", inputResult.getFirstViolationMessage());
            return Flux.error(new GuardrailViolationException(
                    ValidationPhase.INPUT, inputResult.violations(), inputResult.getFirstViolationMessage()
            ));
        }

        return Flux.defer(() -> {
            StringBuilder buffer = new StringBuilder();
            AtomicBoolean blocked = new AtomicBoolean(false);
            return chain.nextStream(request)
                    .takeWhile(chunk -> !blocked.get())
                    .concatMap(chunk -> {
                        if (blocked.get()) {
                            return Flux.empty();
                        }
                        String chunkText = extractResponseText(chunk);
                        if (!chunkText.isEmpty()) {
                            buffer.append(chunkText);
                            GuardrailResult outputResult = guardrailService.evaluate(buffer.toString(), ValidationPhase.OUTPUT);
                            if (!outputResult.valid()) {
                                blocked.set(true);
                                log.warn("[GUARDRAIL] [OUTPUT-BLOCKED] Stream buffer: {}", outputResult.getFirstViolationMessage());
                                return Flux.error(new GuardrailViolationException(
                                        ValidationPhase.OUTPUT, outputResult.violations(), outputResult.getFirstViolationMessage()
                                ));
                            }
                        }
                        return Flux.just(chunk);
                    });
        });
    }

    private String extractPromptText(ChatClientRequest request) {
        List<Message> instructions = request.prompt().getInstructions();
        for (int i = instructions.size() - 1; i >= 0; i--) {
            if (instructions.get(i) instanceof UserMessage userMessage && userMessage.getText() != null) {
                return userMessage.getText();
            }
        }
        return "";
    }

    private String extractResponseText(ChatClientResponse response) {
        if (response == null || response.chatResponse() == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Generation generation : response.chatResponse().getResults()) {
            if (generation.getOutput().getText() != null) {
                sb.append(generation.getOutput().getText());
            }
        }
        return sb.toString();
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public @NonNull String getName() {
        return getClass().getSimpleName();
    }
}
