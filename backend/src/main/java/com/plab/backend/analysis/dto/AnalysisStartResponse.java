
package com.plab.backend.analysis.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AnalysisStartResponse(

    @JsonProperty("analysis_id")
    Long analysisId,

    @JsonProperty("status")
    String status

) {
}
