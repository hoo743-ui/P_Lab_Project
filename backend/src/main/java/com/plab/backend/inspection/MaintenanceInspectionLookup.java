package com.plab.backend.inspection;

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnExpression("${plab.maintenance.create-enabled:false} || ${plab.maintenance.read-enabled:false}")
@RequiredArgsConstructor
public class MaintenanceInspectionLookup implements MaintenanceRecordLookup {

    private final InspectionRequestLookup inspections;

    @Override
    public Optional<String> findSensorKeyByJudgmentId(long judgmentId) {
        return Optional.ofNullable(inspections.findByJudgmentIds(List.of(judgmentId)).get(judgmentId))
                .map(InspectionRequestLookup.JudgmentContext::sensor);
    }
}
