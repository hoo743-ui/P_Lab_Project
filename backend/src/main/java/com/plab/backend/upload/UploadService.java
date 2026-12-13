
package com.plab.backend.upload;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.upload.dto.UploadResponse;
import com.plab.backend.upload.dto.CsvPreviewResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import software.amazon.awssdk.core.exception.SdkException;

@Service
public class UploadService {

    private final AnalysisSessionRepository sessionRepository;
    private final UploadedFileRepository fileRepository;
    private final SensorMeasurementRepository measurementRepository;
    private final CsvValidator csvValidator;
    private final CsvStorageService csvStorageService;
    private final JdbcTemplate jdbcTemplate;
    private final SensorMeasurementWriter measurementWriter;

    public UploadService(
        AnalysisSessionRepository sessionRepository,
        UploadedFileRepository fileRepository,
        SensorMeasurementRepository measurementRepository,
        CsvValidator csvValidator,
        CsvStorageService csvStorageService,
        JdbcTemplate jdbcTemplate,
        SensorMeasurementWriter measurementWriter
    ) {
        this.sessionRepository = sessionRepository;
        this.fileRepository = fileRepository;
        this.measurementRepository = measurementRepository;
        this.csvValidator = csvValidator;
        this.csvStorageService = csvStorageService;
        this.jdbcTemplate = jdbcTemplate;
        this.measurementWriter = measurementWriter;
    }

    @Transactional
    public UploadResponse upload(
        Long userId,
        LocalDate dataDate,
        Long equipmentId,
        MultipartFile file
    ) {

        if (userId == null
            || dataDate == null
            || equipmentId == null
            || file == null
            || file.isEmpty()) {
            throw new BusinessException(
                CommonErrorCode.INVALID_INPUT
            );
        }

        if (file.getSize() > CsvValidator.MAX_FILE_SIZE) {
            throw new BusinessException(
                CommonErrorCode.PAYLOAD_TOO_LARGE
            );
        }

        String originalName = file.getOriginalFilename();

        if (originalName == null
            || originalName.length() > 255
            || !originalName.toLowerCase(
            java.util.Locale.ROOT
        ).endsWith(".csv")) {
            throw new BusinessException(
                CommonErrorCode.CSV_INVALID
            );
        }

        Integer equipmentCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM equipments WHERE equipment_id = ?",
            Integer.class,
            equipmentId
        );

        if (equipmentCount == null || equipmentCount == 0) {
            throw new BusinessException(
                CommonErrorCode.NOT_FOUND,
                "설비를 찾을 수 없습니다"
            );
        }

        byte[] content;

        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException(
                CommonErrorCode.INTERNAL_ERROR
            );
        }

        CsvValidator.ValidationResult validation =
            csvValidator.validate(content);

        if (validation.valid()
            && (!validation.startTimestamp()
            .toLocalDate().equals(dataDate)
            || !validation.endTimestamp()
            .toLocalDate().equals(dataDate))) {

            validation = new CsvValidator.ValidationResult(
                false,
                validation.rowCount(),
                validation.measurementColumnCount(),
                validation.startTimestamp(),
                validation.endTimestamp(),
                java.util.List.of("date_mismatch")
            );
        }

        AnalysisSession session = sessionRepository
            .findByDataDate(dataDate)
            .orElseGet(() -> sessionRepository.saveAndFlush(
                AnalysisSession.create(userId, dataDate)
            ));

        if (session.getStatus() != AnalysisSession.Status.UPLOADING
            && session.getStatus() != AnalysisSession.Status.FAILED) {

            throw new BusinessException(
                CommonErrorCode.CONFLICT,
                "현재 상태에서는 파일을 업로드할 수 없습니다"
            );
        }

        String filePath;

        try {
            filePath = csvStorageService.save(
                session.getId(),
                equipmentId,
                content
            );
        } catch (IOException | SdkException e) {
            throw new BusinessException(
                CommonErrorCode.INTERNAL_ERROR,
                "CSV 파일 저장에 실패했습니다"
            );
        }

        Optional<UploadedFile> existingFile =
            fileRepository.findBySessionIdAndEquipmentId(
                session.getId(),
                equipmentId
            );

        UploadedFile uploadedFile;

        if (existingFile.isPresent()) {

            uploadedFile = existingFile.get();

            measurementRepository.deleteAllByFileId(
                uploadedFile.getId()
            );

            uploadedFile.replaceFile(
                originalName,
                filePath,
                file.getSize(),
                userId,
                LocalDateTime.now()
            );

        } else {

            uploadedFile = UploadedFile.create(
                session.getId(),
                equipmentId,
                originalName,
                filePath,
                file.getSize(),
                userId,
                LocalDateTime.now(),
                UploadedFile.ValidationStatus.INVALID
            );
        }

        uploadedFile.applyValidation(validation);

        fileRepository.saveAndFlush(uploadedFile);
        /*
        if (validation.valid()) {
            measurementWriter.save(
                uploadedFile.getId(),
                equipmentId,
                content
            );
        }
         */

        return UploadResponse.from(
            session,
            fileRepository.findAllBySessionId(session.getId())
        );
    }

    @Transactional(readOnly = true)
    public UploadResponse getUpload(Long uploadId) {

        AnalysisSession session = findSession(uploadId);

        return UploadResponse.from(
            session,
            fileRepository.findAllBySessionId(uploadId)
        );
    }


    @Transactional(readOnly = true)
    public CsvPreviewResponse getPreview(
        Long uploadId,
        Long fileId
    ) {

        findSession(uploadId);

        UploadedFile file = fileRepository
            .findByIdAndSessionId(fileId, uploadId)
            .orElseThrow(() -> new BusinessException(
                CommonErrorCode.NOT_FOUND
            ));

        byte[] content;

        try {
            content = csvStorageService.read(
                file.getFilePath()
            );
        } catch (IOException | SdkException e) {
            throw new BusinessException(
                CommonErrorCode.INTERNAL_ERROR,
                "CSV 파일 조회에 실패했습니다"
            );
        }

        String text = new String(
            content,
            StandardCharsets.UTF_8
        );

        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }

        List<List<String>> records;

        try {
            records = csvValidator.parseCsv(text);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(
                CommonErrorCode.CSV_INVALID
            );
        }

        if (records.isEmpty()) {
            throw new BusinessException(
                CommonErrorCode.CSV_INVALID
            );
        }

        List<String> columns = records.get(0);

        List<List<String>> rows = records.stream()
            .skip(1)
            .filter(row -> !row.stream()
                .allMatch(String::isBlank))
            .limit(3)
            .toList();

        return new CsvPreviewResponse(
            fileId,
            columns,
            rows
        );
    }

    @Transactional
    public void cancelUpload(Long uploadId) {

        AnalysisSession session = findSession(uploadId);

        if (session.getStatus()
            != AnalysisSession.Status.UPLOADING
            && session.getStatus()
            != AnalysisSession.Status.FAILED) {

            throw new BusinessException(
                CommonErrorCode.CONFLICT,
                "현재 상태에서는 업로드를 취소할 수 없습니다"
            );
        }

        sessionRepository.delete(session);
        sessionRepository.flush();
    }

    private AnalysisSession findSession(Long uploadId) {

        return sessionRepository.findById(uploadId)
            .orElseThrow(() -> new BusinessException(
                CommonErrorCode.NOT_FOUND
            ));
    }
}
