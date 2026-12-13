package com.plab.backend.inspection;

import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.global.response.ErrorResponse;
import com.plab.backend.inspection.dto.CheckInspectionItemRequest;
import com.plab.backend.inspection.dto.CheckInspectionItemResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "점검·정비 요청")
@RestController
@ConditionalOnProperty(name = "plab.inspection.check-enabled", havingValue = "true")
@RequiredArgsConstructor
public class InspectionItemCheckController {

    private final InspectionItemCheckService checkService;

    @Operation(summary = "점검 항목 현장 확인 상태 저장")
    @PutMapping("/api/inspection-requests/{request_id}/items/{item_id}/check")
    public ApiResponse<CheckInspectionItemResponse> check(
            @PathVariable("request_id") long requestId, @PathVariable("item_id") long itemId,
            @Valid @RequestBody CheckInspectionItemRequest request, Principal principal
    ) {
        return ApiResponse.of(checkService.save(requestId, itemId, request.checked().booleanValue(), principal.getName()));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    @ResponseStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
    ErrorResponse unsupportedMediaType() {
        var error = InspectionRequestErrorCode.UNSUPPORTED_MEDIA_TYPE;
        return ErrorResponse.of(error.getCode(), error.getMessage());
    }
}
