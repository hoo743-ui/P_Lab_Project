package com.plab.backend.judgment;

import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.judgment.dto.SaveJudgmentRequest;
import com.plab.backend.judgment.dto.SaveJudgmentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "센서 판정")
@RestController
@RequiredArgsConstructor
public class JudgmentController {

    private final JudgmentService judgmentService;

    @Operation(summary = "센서 판정 저장 및 수정")
    @PutMapping(path = "/api/analyses/{analysis_id}/equipment/{equipment_id}/sensors/{sensor}/judgment",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<SaveJudgmentResponse> save(
            @PathVariable("analysis_id") long analysisId,
            @PathVariable("equipment_id") long equipmentId,
            @PathVariable("sensor") String sensor,
            @Valid @RequestBody SaveJudgmentRequest request,
            Principal principal
    ) {
        return ApiResponse.of(judgmentService.save(analysisId, equipmentId, sensor,
                Judgment.Decision.valueOf(request.judgment()), principal.getName()));
    }
}
