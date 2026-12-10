package com.pulsewatch.repository;

import com.pulsewatch.entity.MonitorStatus;
import com.pulsewatch.entity.MonitoredEndpoint;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link MonitoredEndpoint} entities.
 */
public interface MonitoredEndpointRepository extends JpaRepository<MonitoredEndpoint, Long> {

    List<MonitoredEndpoint> findAllByOrderByCreatedAtDesc();

    List<MonitoredEndpoint> findByEnabledOrderByCreatedAtDesc(boolean enabled);

    List<MonitoredEndpoint> findByEnabledTrue();

    long countByEnabledTrue();

    long countByStatus(MonitorStatus status);

    boolean existsByUrlIgnoreCase(String url);

    boolean existsByUrlIgnoreCaseAndIdNot(String url, Long id);
}
