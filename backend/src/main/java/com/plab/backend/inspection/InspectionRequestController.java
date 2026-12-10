package com.plab.backend.inspection;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.inspection.dto.InspectionRequestDetailResponse;
import com.plab.backend.inspection.dto.InspectionRequestListResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "점검·정비 요청")
@RestController
@RequestMapping("/api/inspection-requests")
@ConditionalOnProperty(name = "plab.inspection.read-enabled", havingValue = "true")
@RequiredArgsConstructor
public class InspectionRequestController {

    private final InspectionRequestService inspectionRequestService;

    @Operation(summary = "점검·정비 요청 목록 조회")
    @GetMapping
    public ApiResponse<InspectionRequestListResponse> list(
            @RequestParam(name = "status", required = false) InspectionRequest.Status status,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size
    ) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT, "조회 조건을 확인해 주세요");
        }
        return ApiResponse.of(inspectionRequestService.list(status, page, size));
    }

    @Operation(summary = "점검·정비 요청 상세 조회")
    @GetMapping("/{request_id}")
    public ApiResponse<InspectionRequestDetailResponse> detail(
            @PathVariable("request_id") long requestId, Authentication authentication
    ) {
        boolean fieldUser = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_USER".equals(authority.getAuthority()));
        return ApiResponse.of(inspectionRequestService.detail(requestId, fieldUser));
    }
}
