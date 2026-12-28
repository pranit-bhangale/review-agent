package com.pranit.agent.shared.model;

import lombok.Builder;

@Builder
public record ReviewQuestion(String text, String focusArea) {
    public ReviewQuestion {
        focusArea = (focusArea == null || focusArea.isBlank()) ? "general" : focusArea.trim();
    }

    public static ReviewQuestion of(String text) {
        return ReviewQuestion.builder().text(text).focusArea("general").build();
    }
}
