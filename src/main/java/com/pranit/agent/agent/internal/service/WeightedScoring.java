package com.pranit.agent.agent.internal.service;

import com.pranit.agent.agent.model.ExecutionReport;
import com.pranit.agent.agent.model.ScoreCard;
import com.pranit.agent.agent.model.ScoringProperties;
import com.pranit.agent.shared.contract.Scoring;
import com.pranit.agent.shared.model.ReviewQuestion;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class WeightedScoring implements Scoring<ExecutionReport, ScoreCard> {

    private final ScoringProperties properties;

    @Override
    public ScoreCard evaluate(ExecutionReport report, ReviewQuestion question) {
        int findingCount = report.findings().size();
        int citationCount = report.citations().size();
        int limitationCount = report.limitations().size();
        int accuracy = clamp(findingCount == 0 ? 30 : 65 + Math.min(30, citationCount * 10) - Math.min(20, limitationCount * 5));
        int completeness = clamp(findingCount == 0 ? 25 : 55 + Math.min(45, findingCount * 12));
        int evidence = clamp(citationCount == 0 ? 20 : 50 + Math.min(50, citationCount * 15));
        int clarity = clamp((report.summary() != null && !report.summary().isBlank()) ? 85 : 40);
        double totalWeight = properties.accuracyWeight()
                + properties.completenessWeight()
                + properties.evidenceWeight()
                + properties.clarityWeight();
        double weighted = (accuracy * properties.accuracyWeight()
                + completeness * properties.completenessWeight()
                + evidence * properties.evidenceWeight()
                + clarity * properties.clarityWeight()) / totalWeight;
        int overall = clamp((int) Math.round(weighted));
        boolean passed = overall >= properties.passThreshold();
        double confidence = Math.clamp((citationCount * 0.2) + (findingCount * 0.1) - (limitationCount * 0.05), 0.1, 1.0);
        Map<String, Integer> dimensions = new LinkedHashMap<>();
        dimensions.put("accuracy", accuracy);
        dimensions.put("completeness", completeness);
        dimensions.put("evidence", evidence);
        dimensions.put("clarity", clarity);
        String summary = (passed ? "PASS" : "NEEDS_REVIEW")
                + " (" + overall + "/100, threshold " + properties.passThreshold() + ") based on "
                + findingCount + " findings and " + citationCount + " citations.";
        return ScoreCard.builder()
                .overallScore(overall)
                .passed(passed)
                .threshold(properties.passThreshold())
                .confidence(Math.round(confidence * 100.0) / 100.0)
                .dimensionScores(dimensions)
                .summary(summary)
                .build();
    }

    private static int clamp(int score) {
        return Math.clamp(score, 0, 100);
    }
}
