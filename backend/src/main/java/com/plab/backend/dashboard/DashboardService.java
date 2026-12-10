package com.plab.backend.dashboard;

import com.plab.backend.dashboard.dto.DashboardResponses.*;
import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DashboardService {
    private final DashboardRepository repository;
    public DashboardService(DashboardRepository repository) { this.repository = repository; }

    public Field field(LocalDate date) {
        Session session = repository.session(date, false);
        ReviewCounts review = session == null ? ReviewCounts.empty()
                : repository.reviewCounts(session.analysisId());
        return new Field(date, session, repository.inspectionCounts(),
                repository.maintenanceCounts(null, false), review);
    }
    public Admin admin(LocalDate date) {
        Session session = repository.session(date, true);
        return new Admin(date, session, session == null ? List.of() : repository.equipments(session.analysisId()),
                session == null ? new MaintenanceCounts(0, 0) : repository.maintenanceCounts(session.analysisId(), true));
    }
    public Statistics statistics(LocalDate date, Long analysisId) {
        if (analysisId != null && analysisId <= 0) throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        var rows = repository.statistics(date, analysisId);
        Counts total = rows.stream().map(EquipmentStatistics::counts)
                .reduce(new Counts(0, 0, 0, 0, 0), Counts::plus);
        return new Statistics(date, analysisId, total, rows);
    }
}
