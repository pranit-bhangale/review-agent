package com.pranit.agent.hitl.internal;

import com.pranit.agent.hitl.api.HitlCheckpointStore;
import com.pranit.agent.shared.model.RunId;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory checkpoint store with TTL-based eviction to prevent
 * abandoned HITL runs from leaking memory.
 */
@Component
public class InMemoryHitlCheckpointStore<S> implements HitlCheckpointStore<S> {

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(30);

    private final Duration ttl;
    private final Map<RunId, StoredCheckpoint<S>> checkpoints = new ConcurrentHashMap<>();

    public InMemoryHitlCheckpointStore() {
        this(DEFAULT_TTL);
    }

    public InMemoryHitlCheckpointStore(Duration ttl) {
        this.ttl = Objects.requireNonNull(ttl, "ttl must not be null");
    }

    @Override
    public void save(RunId runId, S state) {
        Objects.requireNonNull(runId, "runId must not be null");
        Objects.requireNonNull(state, "state must not be null");
        evictExpired();
        checkpoints.put(runId, new StoredCheckpoint<>(state, Instant.now().plus(ttl)));
    }

    @Override
    public Optional<S> find(RunId runId) {
        if (runId == null) {
            return Optional.empty();
        }
        StoredCheckpoint<S> entry = checkpoints.get(runId);
        if (entry == null) {
            return Optional.empty();
        }
        if (Instant.now().isAfter(entry.expiresAt())) {
            checkpoints.remove(runId, entry);
            return Optional.empty();
        }
        return Optional.of(entry.state());
    }

    @Override
    public void delete(RunId runId) {
        if (runId != null) {
            checkpoints.remove(runId);
        }
    }

    @PreDestroy
    public void clear() {
        checkpoints.clear();
    }

    private void evictExpired() {
        Instant now = Instant.now();
        checkpoints.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
    }

    private record StoredCheckpoint<S>(S state, Instant expiresAt) {
    }
}
