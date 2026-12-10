package com.pulsewatch.repository;

import com.pulsewatch.entity.MonitoringResult;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link MonitoringResult} historical check records.
 */
public interface MonitoringResultRepository extends JpaRepository<MonitoringResult, Long> {

    List<MonitoringResult> findByEndpointIdOrderByCheckedAtDesc(Long endpointId, Pageable pageable);

    long countByEndpointId(Long endpointId);

    long countByEndpointIdAndSuccessTrue(Long endpointId);

    long countBySuccessTrue();

    @Query("select avg(r.responseTimeMs) from MonitoringResult r where r.endpoint.id = :endpointId")
    Double findAverageResponseTimeMsByEndpointId(@Param("endpointId") Long endpointId);

    @Query("select min(r.responseTimeMs) from MonitoringResult r where r.endpoint.id = :endpointId")
    Long findMinResponseTimeMsByEndpointId(@Param("endpointId") Long endpointId);

    @Query("select max(r.responseTimeMs) from MonitoringResult r where r.endpoint.id = :endpointId")
    Long findMaxResponseTimeMsByEndpointId(@Param("endpointId") Long endpointId);

    @Query("select avg(r.responseTimeMs) from MonitoringResult r")
    Double findOverallAverageResponseTimeMs();
}
