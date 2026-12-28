package com.pranit.agent.agent.model;

import lombok.Builder;

import java.util.List;

@Builder
public record ExecutionReport(
        String summary,
        List<StepFinding> findings,
        List<String> citations,
        List<String> limitations
) {
    public ExecutionReport {
        findings = findings == null ? List.of() : List.copyOf(findings);
        citations = citations == null ? List.of() : List.copyOf(citations);
        limitations = limitations == null ? List.of() : List.copyOf(limitations);
    }

    @Builder
    public record StepFinding(
            int stepOrder,
            String stepTitle,
            String observation,
            String evidence,
            String citation
    ) {
    }
}
