package com.pranit.agent.session.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReviewSessionRepository extends JpaRepository<ReviewSessionEntity, String> {

    List<ReviewSessionEntity> findAllByOrderByUpdatedAtDesc();
}
