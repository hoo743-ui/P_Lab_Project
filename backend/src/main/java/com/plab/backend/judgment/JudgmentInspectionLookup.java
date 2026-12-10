package com.plab.backend.judgment;

import java.util.Set;

/** Reads sensor-level assignments and equipment-level locks from the inspection service. */
public interface JudgmentInspectionLookup {

    InspectionState findInspectionState(long analysisId, Set<Long> judgmentIds, Set<Long> equipmentIds);

    record InspectionState(Set<Long> requestedJudgmentIds, Set<Long> lockedEquipmentIds) {
    }
}
