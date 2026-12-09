package com.plab.backend.inspection;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "정비 기록")
@RestController
@RequiredArgsConstructor
public class MaintenanceRecordDeleteController {

    private final MaintenanceRecordDeleteService service;

    @Operation(summary = "정비 기록 삭제")
    @DeleteMapping("/api/maintenance-records/{record_id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @PathVariable("record_id") long recordId,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            Principal principal
    ) {
        service.delete(recordId, MaintenanceRecordVersion.parseIfMatch(ifMatch), principal.getName());
    }
}
