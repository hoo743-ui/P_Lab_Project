package com.plab.backend.inspection;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Reads submission state and saved judgments through the owning services. */
public interface InspectionRequestCreationLookup {

    Optional<AnalysisSubmission> findAnalysis(long analysisId);

    Map<Long, JudgmentTarget> findJudgments(Collection<Long> judgmentIds);

    record AnalysisSubmission(boolean submitted) {
    }

    record JudgmentTarget(long analysisId, long equipmentId, String sensor, Decision decision) {
    }

    enum Decision {
        NORMAL,
        ACTUAL_ANOMALY
    }
}
