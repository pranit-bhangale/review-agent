package com.pranit.agent.session.api;

import com.pranit.agent.session.model.ReviewSession;
import com.pranit.agent.shared.model.TokenUsage;
import org.jspecify.annotations.Nullable;

import java.util.List;

public interface ReviewSessionService {

    ReviewSession createSession(@Nullable String title, @Nullable String dataSourceId);

    ReviewSession requireSession(String sessionId);

    List<ReviewSession> listSessions();

    void recordTokenUsage(String sessionId, TokenUsage delta);

    void deleteSession(String sessionId);
}
