package com.pranit.agent.workflow.api;

import com.pranit.agent.agent.model.ReviewPlan;
import com.pranit.agent.agent.model.ReviewRequest;
import com.pranit.agent.agent.model.Verdict;
import com.pranit.agent.hitl.model.HitlDecision;
import com.pranit.agent.shared.model.ReviewOutcome;
import com.pranit.agent.shared.model.ReviewStreamEvent;
import com.pranit.agent.shared.model.RunId;

import java.util.function.Consumer;

public interface ReviewOrchestrator {

    ReviewOutcome<Verdict> startReview(ReviewRequest request, Consumer<ReviewStreamEvent> eventSink);

    ReviewOutcome<Verdict> resumeReview(RunId runId, HitlDecision<ReviewPlan> decision, Consumer<ReviewStreamEvent> eventSink);
}
