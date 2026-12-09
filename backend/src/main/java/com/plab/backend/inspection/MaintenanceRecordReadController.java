package com.plab.backend.inspection;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.inspection.dto.MaintenanceRecordDetailResponse;
import com.plab.backend.inspection.dto.MaintenanceRecordListResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "정비 기록")
@RestController
@RequestMapping("/api/maintenance-records")
@ConditionalOnProperty(name = "plab.maintenance.read-enabled", havingValue = "true")
@RequiredArgsConstructor
public class MaintenanceRecordReadController {

    private final MaintenanceRecordReadService service;

    @Operation(summary = "정비 기록 목록 조회")
    @GetMapping
    public ApiResponse<MaintenanceRecordListResponse> list(
            @RequestParam(name = "status", required = false) MaintenanceRecord.Status status,
            @RequestParam(name = "request_id", required = false) Long requestId,
            @RequestParam(name = "equipment_id", required = false) Long equipmentId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size
    ) {
        if (page < 0 || size < 1 || size > 100 || (requestId != null && requestId <= 0)
                || (equipmentId != null && equipmentId <= 0)) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT, "조회 조건을 확인해 주세요");
        }
        return ApiResponse.of(service.list(status, requestId, equipmentId, page, size));
    }

    @Operation(summary = "정비 기록 상세 조회")
    @GetMapping("/{record_id}")
    public ResponseEntity<ApiResponse<MaintenanceRecordDetailResponse>> detail(@PathVariable("record_id") long recordId) {
        var detail = service.detail(recordId);
        return ResponseEntity.ok().eTag("\"" + detail.version() + "\"").body(ApiResponse.of(detail));
    }
}
