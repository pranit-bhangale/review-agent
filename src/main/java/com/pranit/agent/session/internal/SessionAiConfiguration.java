package com.pranit.agent.session.internal;

import com.pranit.agent.session.model.SessionProperties;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class SessionAiConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public SessionRepository springAiSessionRepository() {
        return InMemorySessionRepository.builder().build();
    }

    @Bean
    @ConditionalOnMissingBean
    public SessionService springAiSessionService(SessionRepository sessionRepository, SessionProperties properties) {
        return DefaultSessionService.builder()
                .sessionRepository(sessionRepository)
                .defaultTimeToLive(properties.ttl())
                .build();
    }

    @Bean
    public List<Advisor> sessionAdvisors(SessionService sessionService, SessionProperties properties) {
        return SessionAdvisors.builder(sessionService)
                .compaction(
                        new TurnCountTrigger(properties.compactionTriggerTurns()),
                        WindowCompactionStrategy.builder()
                                .lastTurns(properties.compactionLastTurns())
                                .build()
                )
                .build();
    }
}
