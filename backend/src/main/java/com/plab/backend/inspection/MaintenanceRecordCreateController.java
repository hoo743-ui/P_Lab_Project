package com.plab.backend.inspection;

import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.global.response.ErrorResponse;
import com.plab.backend.inspection.dto.CreateMaintenanceRecordRequest;
import com.plab.backend.inspection.dto.CreateMaintenanceRecordResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "정비 기록")
@RestController
@ConditionalOnProperty(name = "plab.maintenance.create-enabled", havingValue = "true")
@RequiredArgsConstructor
public class MaintenanceRecordCreateController {

    private final MaintenanceRecordCreateService service;

    @Operation(summary = "정비 기록 작성 및 검토 요청")
    @PostMapping("/api/maintenance-records")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CreateMaintenanceRecordResponse> create(
            @Valid @RequestBody CreateMaintenanceRecordRequest request, Principal principal
    ) {
        return ApiResponse.of(service.create(request, principal.getName()));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    @ResponseStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
    ErrorResponse unsupportedMediaType() {
        var error = MaintenanceRecordErrorCode.UNSUPPORTED_MEDIA_TYPE;
        return ErrorResponse.of(error.getCode(), error.getMessage());
    }
}
