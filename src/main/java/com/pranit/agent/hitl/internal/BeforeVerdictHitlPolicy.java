package com.pranit.agent.hitl.internal;

import com.pranit.agent.hitl.api.HitlPolicy;
import com.pranit.agent.hitl.model.HitlProperties;
import com.pranit.agent.shared.model.HitlContext;
import com.pranit.agent.shared.model.StageType;
import org.springframework.stereotype.Component;

@Component
public class BeforeVerdictHitlPolicy implements HitlPolicy {

    public static final String GATE_ID = "before-verdict";

    private final HitlProperties properties;

    public BeforeVerdictHitlPolicy(HitlProperties properties) {
        this.properties = properties;
    }

    @Override
    public String gateId() {
        return GATE_ID;
    }

    @Override
    public boolean shouldInterrupt(HitlContext context, Object payload) {
        return properties.gates().beforeVerdict()
                && GATE_ID.equals(context.gateId())
                && context.stage() == StageType.VERDICT;
    }
}
