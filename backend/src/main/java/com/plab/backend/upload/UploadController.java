
package com.plab.backend.upload;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.upload.dto.CsvPreviewResponse;
import com.plab.backend.upload.dto.UploadResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.time.LocalDate;
import java.util.List;

import lombok.RequiredArgsConstructor;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "CSV 관리")
@RestController
@RequestMapping("/api/uploads")
@RequiredArgsConstructor
public class UploadController {

    private final UploadService uploadService;
    private final JdbcTemplate jdbcTemplate;

    @Operation(summary = "CSV 업로드 및 검증")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<UploadResponse> upload(
        @RequestParam("data_date")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate dataDate,

        @RequestParam("equipment_id")
        Long equipmentId,

        @RequestParam("file")
        MultipartFile file,

        Authentication authentication
    ) {
        Long userId = getCurrentUserId(authentication);

        return ApiResponse.of(
            uploadService.upload(
                userId,
                dataDate,
                equipmentId,
                file
            )
        );
    }

    @Operation(summary = "업로드 검증 결과 조회")
    @GetMapping("/{upload_id}")
    public ApiResponse<UploadResponse> getUpload(
        @PathVariable("upload_id") Long uploadId,
        Authentication authentication
    ) {
        getCurrentUserId(authentication);

        return ApiResponse.of(
            uploadService.getUpload(uploadId)
        );
    }

    @Operation(summary = "CSV 미리보기 조회")
    @GetMapping("/{upload_id}/files/{file_id}/preview")
    public ApiResponse<CsvPreviewResponse> getPreview(
        @PathVariable("upload_id") Long uploadId,
        @PathVariable("file_id") Long fileId,
        Authentication authentication
    ) {
        getCurrentUserId(authentication);

        return ApiResponse.of(
            uploadService.getPreview(uploadId, fileId)
        );
    }

    @Operation(summary = "업로드 취소")
    @DeleteMapping("/{upload_id}")
    public ApiResponse<Void> cancelUpload(
        @PathVariable("upload_id") Long uploadId,
        Authentication authentication
    ) {
        getCurrentUserId(authentication);

        uploadService.cancelUpload(uploadId);

        return ApiResponse.of(null);
    }

    private Long getCurrentUserId(
        Authentication authentication
    ) {
        if (authentication == null
            || !authentication.isAuthenticated()) {
            throw new BusinessException(
                CommonErrorCode.UNAUTHORIZED
            );
        }

        boolean isUser = authentication.getAuthorities()
            .stream()
            .anyMatch(authority ->
                authority.getAuthority()
                    .equals("ROLE_USER"));

        if (!isUser) {
            throw new BusinessException(
                CommonErrorCode.FORBIDDEN
            );
        }

        List<Long> userIds = jdbcTemplate.queryForList(
            """
            SELECT user_id
            FROM users
            WHERE email = ?
              AND role = 'USER'
            """,
            Long.class,
            authentication.getName()
        );

        if (userIds.isEmpty()) {
            throw new BusinessException(
                CommonErrorCode.UNAUTHORIZED
            );
        }

        return userIds.get(0);
    }
}
