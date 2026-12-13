package com.plab.backend.inspection;

import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.inspection.dto.MaintenanceRecordConfirmationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "정비 기록")
@RestController
@RequiredArgsConstructor
public class MaintenanceRecordConfirmationController {

    private final MaintenanceRecordConfirmationService service;

    @Operation(summary = "정비 기록 확정")
    @PostMapping("/api/maintenance-records/{record_id}/confirmation")
    public ApiResponse<MaintenanceRecordConfirmationResponse> confirm(
            @PathVariable("record_id") long recordId,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            Principal principal
    ) {
        return ApiResponse.of(service.confirm(recordId, MaintenanceRecordVersion.parseIfMatch(ifMatch),
                principal.getName()));
    }
}
