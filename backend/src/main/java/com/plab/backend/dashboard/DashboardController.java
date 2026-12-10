package com.plab.backend.dashboard;

import com.plab.backend.dashboard.dto.DashboardResponses.*;
import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Dashboard")
public class DashboardController {
    private final DashboardService service;
    public DashboardController(DashboardService service) { this.service = service; }

    @GetMapping("/api/dashboard/field")
    @Operation(summary = "현장 사용자 대시보드 조회")
    public ApiResponse<Field> field(Authentication auth,
            @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        requireRole(auth, "USER");
        return ApiResponse.of(service.field(date));
    }
    @GetMapping("/api/dashboard/admin")
    @Operation(summary = "관리자 대시보드 조회")
    public ApiResponse<Admin> admin(Authentication auth,
            @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        requireRole(auth, "ADMIN");
        return ApiResponse.of(service.admin(date));
    }
    @GetMapping("/api/statistics/judgments")
    @Operation(summary = "판정 통계 조회")
    public ApiResponse<Statistics> statistics(Authentication auth,
            @RequestParam(value = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(value = "analysis_id", required = false) Long analysisId) {
        requireRole(auth, "ADMIN");
        return ApiResponse.of(service.statistics(date, analysisId));
    }
    private void requireRole(Authentication auth, String role) {
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        if (auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_" + role)))
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
    }
}
