package com.plab.backend.inspection;

import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InspectionAssignmentService {

    private final InspectionItemRepository items;
    private final InspectionRequestEquipmentRepository equipment;

    @Transactional(readOnly = true)
    public InspectionState findInspectionState(long analysisId, Set<Long> judgmentIds, Set<Long> equipmentIds) {
        var requestedJudgments = judgmentIds.isEmpty() ? Set.<Long>of()
                : items.findRequestedJudgmentIds(analysisId, judgmentIds);
        var lockedEquipment = equipmentIds.isEmpty() ? Set.<Long>of()
                : equipment.findLockedEquipmentIds(analysisId, equipmentIds);
        return new InspectionState(Set.copyOf(requestedJudgments), Set.copyOf(lockedEquipment));
    }

    public record InspectionState(Set<Long> requestedJudgmentIds, Set<Long> lockedEquipmentIds) {
    }
}
