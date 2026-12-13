
package com.plab.backend.upload;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnalysisSessionRepository
    extends JpaRepository<AnalysisSession, Long> {

    Optional<AnalysisSession> findByDataDate(LocalDate dataDate);

    boolean existsByDataDate(LocalDate dataDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM AnalysisSession s WHERE s.id = :sessionId")
    Optional<AnalysisSession> findByIdForUpdate(
        @Param("sessionId") Long sessionId
    );
}
