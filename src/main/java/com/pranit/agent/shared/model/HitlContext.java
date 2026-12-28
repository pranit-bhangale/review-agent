package com.pranit.agent.shared.model;

import lombok.Builder;

@Builder
public record HitlContext(
        RunId runId,
        StageType stage,
        String gateId,
        String detail
) {
}
