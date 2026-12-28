package com.pranit.agent.hitl.api;

import com.pranit.agent.shared.model.RunId;

import java.util.Optional;

public interface HitlCheckpointStore<S> {

    void save(RunId runId, S state);

    Optional<S> find(RunId runId);

    void delete(RunId runId);
}
