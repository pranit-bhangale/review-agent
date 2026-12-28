package com.pranit.agent.agent.internal;

import com.pranit.agent.agent.internal.service.WeightedScoring;
import com.pranit.agent.agent.model.ExecutionReport;
import com.pranit.agent.agent.model.ScoringProperties;
import com.pranit.agent.shared.model.ReviewQuestion;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeightedScoringTest {

    @Test
    void scoresStrongEvidenceAboveThreshold() {
        var rubric = new WeightedScoring(ScoringProperties.builder()
                .passThreshold(70)
                .accuracyWeight(0.35)
                .completenessWeight(0.30)
                .evidenceWeight(0.25)
                .clarityWeight(0.10)
                .build());
        var report = ExecutionReport.builder()
                .summary("All checks passed with strong evidence.")
                .findings(List.of(
                        ExecutionReport.StepFinding.builder().stepOrder(1).stepTitle("Check A").observation("Valid").evidence("row 1").citation("table:users#1").build(),
                        ExecutionReport.StepFinding.builder().stepOrder(2).stepTitle("Check B").observation("Valid").evidence("page 2").citation("pdf:page-2").build()
                ))
                .citations(List.of("table:users#1", "pdf:page-2"))
                .limitations(List.of())
                .build();

        var score = rubric.evaluate(report, ReviewQuestion.of("Is data valid?"));
        assertTrue(score.passed());
        assertTrue(score.overallScore() >= 70);
    }

    @Test
    void scoresEmptyFindingsBelowThreshold() {
        var rubric = new WeightedScoring(ScoringProperties.builder().passThreshold(70).build());
        var report = ExecutionReport.builder()
                .summary("")
                .findings(List.of())
                .citations(List.of())
                .limitations(List.of("Missing data"))
                .build();

        var score = rubric.evaluate(report, ReviewQuestion.of("Is data valid?"));
        assertFalse(score.passed());
        assertTrue(score.overallScore() < 70);
    }
}
