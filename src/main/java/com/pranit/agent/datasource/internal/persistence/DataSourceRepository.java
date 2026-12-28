package com.pranit.agent.datasource.internal.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DataSourceRepository extends JpaRepository<DataSourceEntity, String> {

    List<DataSourceEntity> findAllByOrderByCreatedAtDesc();
}
