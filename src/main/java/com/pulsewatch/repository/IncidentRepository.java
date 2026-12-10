package com.pulsewatch.repository;

import com.pulsewatch.entity.Incident;
import com.pulsewatch.entity.IncidentStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link Incident} downtime records.
 */
public interface IncidentRepository extends JpaRepository<Incident, Long> {

    Optional<Incident> findFirstByEndpointIdAndStatusOrderByStartedAtDesc(Long endpointId, IncidentStatus status);

    @EntityGraph(attributePaths = "endpoint")
    List<Incident> findAllByOrderByStartedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = "endpoint")
    List<Incident> findByStatusOrderByStartedAtDesc(IncidentStatus status, Pageable pageable);

    @EntityGraph(attributePaths = "endpoint")
    List<Incident> findByEndpointIdOrderByStartedAtDesc(Long endpointId, Pageable pageable);

    @EntityGraph(attributePaths = "endpoint")
    List<Incident> findByEndpointIdAndStatusOrderByStartedAtDesc(
            Long endpointId,
            IncidentStatus status,
            Pageable pageable
    );

    @EntityGraph(attributePaths = "endpoint")
    Optional<Incident> findWithEndpointById(Long id);

    long countByStatus(IncidentStatus status);
}
