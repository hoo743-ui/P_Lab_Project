package com.plab.backend.analysis;

import com.plab.backend.analysis.dto.*;
import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.upload.AnalysisSession;
import com.plab.backend.upload.AnalysisSessionRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.web.bind.annotation.*;

@Tag(name = "AI 분석")
@RestController
@RequestMapping("/api/analyses")
@RequiredArgsConstructor
public class AnalysisController {
    private final AnalysisService analysisService;
    private final AnalysisQueryService analysisQueryService;
    private final AnalysisSessionRepository sessionRepository;
    private final JdbcTemplate jdbcTemplate;

    @Operation(summary = "AI 분석 시작 및 재시도")
    @PostMapping
    public ApiResponse<AnalysisStartResponse> startAnalysis(
        @Valid @RequestBody AnalysisStartRequest request, Authentication authentication
    ) {
        return ApiResponse.of(analysisService.startAnalysis(request, getCurrentUserId(authentication)));
    }

    @Operation(summary = "분석 진행 상태 조회")
    @GetMapping("/{analysis_id}/status")
    public ApiResponse<AnalysisStatusResponse> getStatus(
        @PathVariable("analysis_id") Long analysisId, Authentication authentication
    ) {
        getCurrentUserId(authentication);
        return ApiResponse.of(analysisQueryService.getStatus(analysisId));
    }

    @Operation(summary = "전체 분석 결과 조회")
    @GetMapping("/{analysis_id}")
    public ApiResponse<AnalysisDetailResponse> getDetail(
        @PathVariable("analysis_id") Long analysisId, Authentication authentication
    ) {
        checkResultAccess(analysisId, authentication);
        return ApiResponse.of(analysisQueryService.getDetail(analysisId));
    }

    @Operation(summary = "설비별 상세 분석 결과 조회")
    @GetMapping("/{analysis_id}/equipment/{equipment_id}")
    public ApiResponse<EquipmentAnalysisResponse> getEquipmentDetail(
        @PathVariable("analysis_id") Long analysisId,
        @PathVariable("equipment_id") Long equipmentId, Authentication authentication
    ) {
        checkResultAccess(analysisId, authentication);
        return ApiResponse.of(analysisQueryService.getEquipmentDetail(analysisId, equipmentId));
    }

    @Operation(summary = "센서 그래프 조회")
    @GetMapping("/{analysis_id}/equipment/{equipment_id}/series")
    public ApiResponse<SensorSeriesResponse> getSensorSeries(
        @PathVariable("analysis_id") Long analysisId,
        @PathVariable("equipment_id") Long equipmentId,
        @RequestParam("sensor") String sensorName, Authentication authentication
    ) {
        checkResultAccess(analysisId, authentication);
        return ApiResponse.of(analysisQueryService.getSensorSeries(analysisId, equipmentId, sensorName));
    }

    private void checkResultAccess(Long analysisId, Authentication authentication) {
        requireAuthenticated(authentication);
        if (hasRole(authentication, "ROLE_ADMIN")) {
            AnalysisSession session = sessionRepository.findById(analysisId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND));
            if (session.getStatus() != AnalysisSession.Status.SUBMITTED) {
                throw new BusinessException(CommonErrorCode.FORBIDDEN);
            }
        } else {
            getCurrentUserId(authentication);
        }
    }

    private void requireAuthenticated(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
            || authentication instanceof AnonymousAuthenticationToken) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
    }

    private boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
            .anyMatch(authority -> role.equals(authority.getAuthority()));
    }

    private Long getCurrentUserId(Authentication authentication) {
        requireAuthenticated(authentication);
        if (!hasRole(authentication, "ROLE_USER")) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        List<Long> userIds = jdbcTemplate.queryForList(
            "SELECT user_id FROM users WHERE email = ? AND role = 'USER'",
            Long.class, authentication.getName());
        if (userIds.isEmpty()) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return userIds.get(0);
    }
}
