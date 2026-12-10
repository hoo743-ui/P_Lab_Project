package com.plab.backend.judgment;

import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.judgment.dto.SensorReviewResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "센서 판정")
@RestController
@RequiredArgsConstructor
public class SensorReviewController {

    private final SensorReviewService service;

    @Operation(summary = "센서 분석 결과 확인 완료")
    @PutMapping("/api/analyses/{analysis_id}/equipment/{equipment_id}/sensors/{sensor}/review")
    public ApiResponse<SensorReviewResponse> review(
            @PathVariable("analysis_id") long analysisId,
            @PathVariable("equipment_id") long equipmentId,
            @PathVariable("sensor") String sensor,
            Principal principal
    ) {
        return ApiResponse.of(service.review(analysisId, equipmentId, sensor, principal.getName()));
    }
}
