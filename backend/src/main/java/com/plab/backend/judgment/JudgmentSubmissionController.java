package com.plab.backend.judgment;

import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.judgment.dto.JudgmentSubmissionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "센서 판정")
@RestController
@RequiredArgsConstructor
public class JudgmentSubmissionController {

    private final JudgmentSubmissionService service;

    @Operation(summary = "관리자에게 분석 결과 전송")
    @PostMapping("/api/analyses/{analysis_id}/submission")
    public ApiResponse<JudgmentSubmissionResponse> submit(@PathVariable("analysis_id") long analysisId,
                                                         Principal principal) {
        return ApiResponse.of(service.submit(analysisId, principal.getName()));
    }
}
