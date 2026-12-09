
package com.plab.backend.upload;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnalysisSessionRepository
    extends JpaRepository<AnalysisSession, Long> {

    Optional<AnalysisSession> findByDataDate(LocalDate dataDate);

    boolean existsByDataDate(LocalDate dataDate);
}
