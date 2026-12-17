package com.premisefold.persistence;

import com.premisefold.dto.ValidationHistoryItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface ValidationResultRepository extends JpaRepository<ValidationResultEntity, UUID> {
    @Override
    @EntityGraph(attributePaths = {"idea", "breakdown"})
    Optional<ValidationResultEntity> findById(UUID id);

    @Query(value = """
            select new com.premisefold.dto.ValidationHistoryItem(
                r.id, r.idea.name, r.score, r.classification, r.createdAt)
            from ValidationResultEntity r
            order by r.createdAt desc, r.id desc
            """, countQuery = "select count(r) from ValidationResultEntity r")
    Page<ValidationHistoryItem> history(Pageable pageable);
}
