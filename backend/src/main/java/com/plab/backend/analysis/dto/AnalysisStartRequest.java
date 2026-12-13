
package com.plab.backend.analysis.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AnalysisStartRequest(

    @JsonProperty("upload_id")
    @NotNull(message = "업로드 ID는 필수입니다.")
    @Positive(message = "업로드 ID는 양수여야 합니다.")
    Long uploadId

) {
}
