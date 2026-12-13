package com.plab.backend.judgment;

import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.judgment.dto.JudgmentListResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "센서 판정")
@RestController
@RequiredArgsConstructor
public class JudgmentReadController {

    private final JudgmentReadService service;

    @Operation(summary = "분석별 센서 판정 내역 조회")
    @GetMapping("/api/analyses/{analysis_id}/judgments")
    public ApiResponse<JudgmentListResponse> list(@PathVariable("analysis_id") long analysisId, Principal principal) {
        return ApiResponse.of(service.list(analysisId, principal.getName()));
    }
}
