package com.pranit.agent.shared.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Human-readable display name for a Spring AI {@code @Tool}-annotated method.
 * Used by {@code ToolCallObservingAdvisor} when emitting SSE {@code tool-call} events
 * without changing the underlying function name sent to the language model.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface ToolDisplayName {

    String value();
}
