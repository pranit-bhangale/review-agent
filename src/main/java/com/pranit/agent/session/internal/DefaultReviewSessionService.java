package com.pranit.agent.session.internal;

import com.pranit.agent.session.api.ReviewSessionService;
import com.pranit.agent.session.exception.SessionNotFoundException;
import com.pranit.agent.session.model.ReviewSession;
import com.pranit.agent.shared.model.TokenUsage;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.SessionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class DefaultReviewSessionService implements ReviewSessionService {

    private final ReviewSessionRepository repository;
    private final SessionService springAiSessionService;

    public DefaultReviewSessionService(
            ReviewSessionRepository repository,
            SessionService springAiSessionService
    ) {
        this.repository = repository;
        this.springAiSessionService = springAiSessionService;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public ReviewSession createSession(@Nullable String title, @Nullable String dataSourceId) {
        String id = "sess-" + UUID.randomUUID();
        Instant now = Instant.now();
        ReviewSessionEntity entity = new ReviewSessionEntity();
        entity.setId(id);
        entity.setTitle(title == null || title.isBlank() ? "Review Session" : title.trim());
        entity.setDataSourceId(dataSourceId == null || dataSourceId.isBlank() ? null : dataSourceId.trim());
        entity.setPromptTokens(0L);
        entity.setCompletionTokens(0L);
        entity.setTotalTokens(0L);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        ReviewSessionEntity saved = repository.save(entity);
        springAiSessionService.create(CreateSessionRequest.builder().id(id).build());
        return toModel(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ReviewSession requireSession(String sessionId) {
        ReviewSessionEntity entity = repository.findById(sessionId).orElseThrow(() -> new SessionNotFoundException(sessionId));
        return toModel(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReviewSession> listSessions() {
        return repository.findAllByOrderByUpdatedAtDesc()
                .stream()
                .map(DefaultReviewSessionService::toModel)
                .toList();
    }

    @Override
    @Transactional
    public void recordTokenUsage(String sessionId, TokenUsage delta) {
        if (sessionId == null || sessionId.isBlank() || delta == null || delta.totalTokens() <= 0) return;
        repository.findById(sessionId).ifPresent(entity -> {
            entity.setPromptTokens(entity.getPromptTokens() + delta.promptTokens());
            entity.setCompletionTokens(entity.getCompletionTokens() + delta.completionTokens());
            entity.setTotalTokens(entity.getTotalTokens() + delta.totalTokens());
            entity.setUpdatedAt(Instant.now());
            repository.save(entity);
        });
    }

    @Override
    @Transactional
    public void deleteSession(String sessionId) {
        if (!repository.existsById(sessionId)) throw new SessionNotFoundException(sessionId);
        repository.deleteById(sessionId);
    }

    private static ReviewSession toModel(ReviewSessionEntity entity) {
        return ReviewSession.builder()
                .id(entity.getId())
                .title(entity.getTitle())
                .dataSourceId(entity.getDataSourceId())
                .promptTokens(entity.getPromptTokens())
                .completionTokens(entity.getCompletionTokens())
                .totalTokens(entity.getTotalTokens())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
