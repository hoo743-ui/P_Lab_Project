package com.plab.backend.inspection;

import java.util.Optional;

/** Reads the sensor key associated with a saved judgment. */
public interface MaintenanceRecordLookup {

    Optional<String> findSensorKeyByJudgmentId(long judgmentId);
}
