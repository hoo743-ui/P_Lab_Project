package com.plab.backend.equipment;

import com.plab.backend.equipment.dto.EquipmentListResponse;
import com.plab.backend.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "설비")
@RestController
@RequestMapping("/api/equipment")
@RequiredArgsConstructor
public class EquipmentController {

    private final EquipmentService equipmentService;

    @Operation(summary = "설비 목록 조회")
    @GetMapping
    public ApiResponse<EquipmentListResponse> list(@ParameterObject @Valid @ModelAttribute EquipmentQuery query) {
        return ApiResponse.of(equipmentService.list(query.keyword(), query.page(), query.size()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ValidationResponse handleInvalidQuery(MethodArgumentNotValidException exception) {
        var fields = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new InvalidField(error.getField(),
                        error.isBindingFailure() ? "정수를 입력해 주세요." : error.getDefaultMessage()))
                .toList();
        return new ValidationResponse(new ValidationError(
                "validation_error", "검색 조건과 페이지 정보를 확인해 주세요.", fields));
    }

    public record EquipmentQuery(
            @Schema(description = "설비 코드·이름 검색어")
            @Size(max = 100, message = "검색어는 100자 이하여야 합니다.") String keyword,
            @Schema(defaultValue = "0")
            @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") Integer page,
            @Schema(defaultValue = "20")
            @Min(value = 1, message = "페이지 크기는 1 이상 100 이하여야 합니다.")
            @Max(value = 100, message = "페이지 크기는 1 이상 100 이하여야 합니다.") Integer size
    ) {
        public EquipmentQuery {
            if (keyword != null) {
                keyword = keyword.strip();
            }
            page = page == null ? 0 : page;
            size = size == null ? 20 : size;
        }
    }

    record ValidationResponse(ValidationError error) {
    }

    record ValidationError(String code, String message, List<InvalidField> fields) {
    }

    record InvalidField(String field, String message) {
    }
}
