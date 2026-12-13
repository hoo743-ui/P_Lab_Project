package com.plab.backend.inspection;

import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.global.response.ErrorResponse;
import com.plab.backend.inspection.dto.CreateInspectionRequest;
import com.plab.backend.inspection.dto.CreateInspectionResponse;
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

@Tag(name = "점검·정비 요청")
@RestController
@ConditionalOnProperty(name = "plab.inspection.create-enabled", havingValue = "true")
@RequiredArgsConstructor
public class InspectionRequestCreateController {

    private final InspectionRequestCreateService service;

    @Operation(summary = "설비 점검·정비 요청 생성")
    @PostMapping("/api/inspection-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CreateInspectionResponse> create(
            @Valid @RequestBody CreateInspectionRequest request, Principal principal
    ) {
        return ApiResponse.of(service.create(request, principal.getName()));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    @ResponseStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
    ErrorResponse unsupportedMediaType() {
        var error = InspectionRequestErrorCode.UNSUPPORTED_MEDIA_TYPE;
        return ErrorResponse.of(error.getCode(), error.getMessage());
    }
}
