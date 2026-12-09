
package com.plab.backend.analysis;

import com.plab.backend.analysis.dto.AnalysisStartRequest;
import com.plab.backend.analysis.dto.AnalysisStartResponse;
import com.plab.backend.analysis.dto.AnalysisStatusResponse;
import com.plab.backend.analysis.dto.AnalysisDetailResponse;
import com.plab.backend.analysis.dto.EquipmentAnalysisResponse;
import com.plab.backend.analysis.dto.SensorSeriesResponse;
import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import java.util.List;

import lombok.RequiredArgsConstructor;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AI 분석")
@RestController
@RequestMapping("/api/analyses")
@RequiredArgsConstructor
public class AnalysisController {

    private final AnalysisService analysisService;
    private final AnalysisQueryService analysisQueryService;
    private final JdbcTemplate jdbcTemplate;

    // 분석 시작 및 재시도
    @Operation(summary = "AI 분석 시작 및 재시도")
    @PostMapping
    public ApiResponse<AnalysisStartResponse> startAnalysis(
        @Valid @RequestBody AnalysisStartRequest request,
        Authentication authentication
    ) {
        Long userId = getCurrentUserId(authentication);

        return ApiResponse.of(
            analysisService.startAnalysis(request, userId)
        );
    }

    // 분석 진행 상태 조회
    @Operation(summary = "분석 진행 상태 조회")
    @GetMapping("/{analysis_id}/status")
    public ApiResponse<AnalysisStatusResponse> getStatus(
        @PathVariable("analysis_id") Long analysisId,
        Authentication authentication
    ) {
        getCurrentUserId(authentication);

        return ApiResponse.of(
            analysisQueryService.getStatus(analysisId)
        );
    }

    // 전체 분석 결과 조회
    @Operation(summary = "전체 분석 결과 조회")
    @GetMapping("/{analysis_id}")
    public ApiResponse<AnalysisDetailResponse> getDetail(
        @PathVariable("analysis_id") Long analysisId,
        Authentication authentication
    ) {
        getCurrentUserId(authentication);

        return ApiResponse.of(
            analysisQueryService.getDetail(analysisId)
        );
    }

    // 설비별 상세 분석 결과 조회
    @Operation(summary = "설비별 상세 분석 결과 조회")
    @GetMapping("/{analysis_id}/equipment/{equipment_id}")
    public ApiResponse<EquipmentAnalysisResponse> getEquipmentDetail(
        @PathVariable("analysis_id") Long analysisId,
        @PathVariable("equipment_id") Long equipmentId,
        Authentication authentication
    ) {
        getCurrentUserId(authentication);

        return ApiResponse.of(
            analysisQueryService.getEquipmentDetail(
                analysisId,
                equipmentId
            )
        );
    }

    // 센서 그래프 조회
    @Operation(summary = "센서 그래프 조회")
    @GetMapping(
        "/{analysis_id}/equipment/{equipment_id}/series"
    )
    public ApiResponse<SensorSeriesResponse> getSensorSeries(
        @PathVariable("analysis_id") Long analysisId,
        @PathVariable("equipment_id") Long equipmentId,
        @RequestParam("sensor_name") String sensorName,
        Authentication authentication
    ) {
        getCurrentUserId(authentication);

        return ApiResponse.of(
            analysisQueryService.getSensorSeries(
                analysisId,
                equipmentId,
                sensorName
            )
        );
    }

    // 현재 로그인한 사용자 ID 조회
    private Long getCurrentUserId(
        Authentication authentication
    ) {
        if (authentication == null
            || !authentication.isAuthenticated()) {

            throw new BusinessException(
                CommonErrorCode.UNAUTHORIZED
            );
        }

        boolean isUser = authentication.getAuthorities()
            .stream()
            .anyMatch(authority ->
                authority.getAuthority()
                    .equals("ROLE_USER"));

        if (!isUser) {
            throw new BusinessException(
                CommonErrorCode.FORBIDDEN
            );
        }

        List<Long> userIds = jdbcTemplate.queryForList(
            """
            SELECT user_id
            FROM users
            WHERE email = ?
              AND role = 'USER'
            """,
            Long.class,
            authentication.getName()
        );

        if (userIds.isEmpty()) {
            throw new BusinessException(
                CommonErrorCode.UNAUTHORIZED
            );
        }

        return userIds.get(0);
    }
}
