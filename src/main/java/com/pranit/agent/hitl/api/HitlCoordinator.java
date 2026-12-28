package com.pranit.agent.hitl.api;

import com.pranit.agent.hitl.model.HitlDecision;
import com.pranit.agent.shared.model.HitlContext;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class HitlCoordinator {

    private final List<HitlPolicy> policies;

    public HitlCoordinator(List<HitlPolicy> policies) {
        this.policies = policies;
    }

    public Optional<HitlPolicy> findTriggeredPolicy(HitlContext context, Object payload) {
        return policies.stream().filter(policy -> policy.shouldInterrupt(context, payload)).findFirst();
    }

    public <P> P resolvePayload(P original, HitlDecision<P> decision) {
        if (decision.action() == HitlDecision.Action.MODIFY && decision.modifiedPayload() != null) {
            return decision.modifiedPayload();
        }
        return original;
    }
}
