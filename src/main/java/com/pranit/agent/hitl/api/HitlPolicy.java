package com.pranit.agent.hitl.api;

import com.pranit.agent.shared.model.HitlContext;

public interface HitlPolicy {

    String gateId();

    boolean shouldInterrupt(HitlContext context, Object payload);
}
