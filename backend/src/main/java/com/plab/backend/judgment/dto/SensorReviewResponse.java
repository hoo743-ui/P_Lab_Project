package com.plab.backend.judgment.dto;

import java.time.Instant;

public record SensorReviewResponse(
        long analysisId, long equipmentId, String sensor, boolean reviewed, Instant reviewedAt,
        long reviewedSensorCount, long totalSensorCount, boolean canSubmit
) {
}
