package com.plab.backend.inspection;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

/** Supplies the analysis data attached to each stored judgment. */
public interface InspectionRequestLookup {

    Map<Long, JudgmentContext> findByJudgmentIds(Collection<Long> judgmentIds);

    record JudgmentContext(long analysisId, long equipmentId, String sensor, BigDecimal healthScore, Condition condition) {
    }

    enum Condition {
        NORMAL,
        WARNING,
        DANGER,
        UNANALYZED
    }
}
