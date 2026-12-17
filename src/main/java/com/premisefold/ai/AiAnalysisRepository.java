package com.premisefold.ai;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AiAnalysisRepository extends JpaRepository<AiAnalysisEntity, UUID> {
    // The parent exists even when no analysis row has been inserted yet.
    @Query(value = "select id from validation_results where id = :id for update", nativeQuery = true)
    Optional<UUID> lockEvaluation(@Param("id") UUID id);
}
