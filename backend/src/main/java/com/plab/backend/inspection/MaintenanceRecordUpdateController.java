package com.plab.backend.inspection;

import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.inspection.dto.UpdateMaintenanceRecordRequest;
import com.plab.backend.inspection.dto.UpdateMaintenanceRecordResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "정비 기록")
@RestController
@RequiredArgsConstructor
public class MaintenanceRecordUpdateController {

    private final MaintenanceRecordUpdateService service;

    @Operation(summary = "정비 기록 수정")
    @PatchMapping("/api/maintenance-records/{record_id}")
    public ResponseEntity<ApiResponse<UpdateMaintenanceRecordResponse>> update(
            @PathVariable("record_id") long recordId,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody UpdateMaintenanceRecordRequest request, Principal principal
    ) {
        var result = service.update(recordId, MaintenanceRecordVersion.parseIfMatch(ifMatch), request, principal.getName());
        return ResponseEntity.ok().eTag("\"" + result.version() + "\"").body(ApiResponse.of(result));
    }
}
