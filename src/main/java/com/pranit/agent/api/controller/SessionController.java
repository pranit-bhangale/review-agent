package com.pranit.agent.api.controller;

import com.pranit.agent.api.model.CreateSessionRequest;
import com.pranit.agent.session.api.ReviewSessionService;
import com.pranit.agent.session.model.ReviewSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    private final ReviewSessionService sessionService;

    public SessionController(ReviewSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping(version = "v1")
    public ResponseEntity<ReviewSession> createSession(@Valid @RequestBody(required = false) CreateSessionRequest body) {
        String title = body == null ? null : body.title();
        String dataSourceId = body == null ? null : body.dataSourceId();
        return ResponseEntity.status(HttpStatus.CREATED).body(sessionService.createSession(title, dataSourceId));
    }

    @GetMapping(version = "v1")
    public List<ReviewSession> listSessions() {
        return sessionService.listSessions();
    }

    @GetMapping(value = "/{sessionId}", version = "v1")
    public ReviewSession getSession(@PathVariable @NotBlank String sessionId) {
        return sessionService.requireSession(sessionId);
    }

    @DeleteMapping(value = "/{sessionId}", version = "v1")
    public ResponseEntity<Void> deleteSession(@PathVariable @NotBlank String sessionId) {
        sessionService.deleteSession(sessionId);
        return ResponseEntity.noContent().build();
    }
}
