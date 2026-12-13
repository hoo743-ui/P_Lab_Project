package com.plab.backend.judgment;

import com.plab.backend.inspection.InspectionAssignmentService;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "plab.judgment.analysis-integration-enabled", havingValue = "true")
@RequiredArgsConstructor
public class InspectionAssignmentLookup implements JudgmentInspectionLookup {

    private final InspectionAssignmentService assignments;

    @Override
    public InspectionState findInspectionState(long analysisId, Set<Long> judgmentIds, Set<Long> equipmentIds) {
        var state = assignments.findInspectionState(analysisId, judgmentIds, equipmentIds);
        return new InspectionState(state.requestedJudgmentIds(), state.lockedEquipmentIds());
    }
}
