package com.agentgate.agentgate.registry.repository;

import com.agentgate.agentgate.registry.entity.ToolEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ToolRepository extends JpaRepository<ToolEntity, String> {

    boolean existsByName(String name);

    Optional<ToolEntity> findByName(String name);
}
