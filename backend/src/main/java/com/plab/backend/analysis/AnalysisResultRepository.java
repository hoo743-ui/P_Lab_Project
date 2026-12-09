package com.plab.backend.analysis;

import com.plab.backend.upload.AnalysisSession;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnalysisResultRepository
    extends JpaRepository<AnalysisResult, Long> {

    List<AnalysisResult> findAllBySessionIdOrderByEquipmentIdAsc(
        Long sessionId
    );

    Optional<AnalysisResult> findBySessionIdAndEquipmentId(
        Long sessionId,
        Long equipmentId
    );

    List<AnalysisResult> findAllBySessionIdAndStatus(
        Long sessionId,
        String status
    );

    Optional<AnalysisResult> findBySessionIdAndFileId(
        Long sessionId,
        Long fileId
    );

    boolean existsBySessionIdAndEquipmentId(
        Long sessionId,
        Long equipmentId
    );

    long countBySessionIdAndStatus(
        Long sessionId,
        String status
    );

    // 과거 건강지수 조회
    @Query("""
        SELECT r
        FROM AnalysisResult r, AnalysisSession s
        WHERE r.sessionId = s.id
          AND r.equipmentId = :equipmentId
          AND s.dataDate BETWEEN :startDate AND :endDate
          AND r.status = 'COMPLETED'
          AND s.status = :sessionStatus
        ORDER BY s.dataDate ASC
        """)
    List<AnalysisResult> findHealthTrend(
        @Param("equipmentId") Long equipmentId,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate,
        @Param("sessionStatus")
        AnalysisSession.Status sessionStatus
    );
}
