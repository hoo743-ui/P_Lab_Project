package com.plab.backend.analysis;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.upload.UploadedFile;
import com.plab.backend.upload.UploadedFileRepository;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnalysisAsyncService {

    private final AnalysisResultRepository resultRepository;
    private final UploadedFileRepository uploadedFileRepository;
    private final AnalysisExecutionService executionService;
    private final AnalysisWorker analysisWorker;

    @Async("analysisExecutor")
    public void execute(Long sessionId) {
        try {
            executionService.startSession(sessionId);
            List<AnalysisResult> results =
                resultRepository.findAllBySessionIdAndStatus(sessionId, "QUEUED");
            for (AnalysisResult result : results) {
                analyzeEquipment(sessionId, result);
            }
            executionService.finishSession(sessionId);
        } catch (RuntimeException e) {
            log.error("비동기 분석 실행 중단: sessionId={}", sessionId, e);
            executionService.recoverSession(sessionId);
        }
    }

    private void analyzeEquipment(Long sessionId, AnalysisResult result) {
        Long resultId = result.getId();
        Long fileId = result.getFileId();
        executionService.startEquipment(sessionId, resultId);
        UploadedFile file = uploadedFileRepository
            .findByIdAndSessionId(fileId, sessionId).orElse(null);
        if (file == null) {
            executionService.failEquipment(sessionId, resultId, "csv_invalid",
                "분석 대상 CSV 파일을 찾을 수 없습니다.", fileId, 0);
            return;
        }
        int uploadVersion = file.getUploadVersion();
        if (file.getValidationStatus() != UploadedFile.ValidationStatus.VALID) {
            executionService.failEquipment(sessionId, resultId, "csv_invalid",
                "CSV 검증을 통과하지 못했습니다.", fileId, uploadVersion);
            return;
        }
        try {
            analysisWorker.analyze(sessionId, resultId, file.getFilePath());
        } catch (BusinessException e) {
            String errorCode = e.getErrorCode() == CommonErrorCode.CSV_INVALID
                ? "csv_invalid" : "ai_unavailable";
            log.warn("AI 분석 오류: sessionId={}, resultId={}, errorCode={}",
                sessionId, resultId, errorCode, e);
            executionService.failEquipment(sessionId, resultId, errorCode,
                e.getMessage(), fileId, uploadVersion);
        } catch (IOException e) {
            log.error("CSV 읽기 실패: resultId={}", resultId, e);
            executionService.failEquipment(sessionId, resultId, "ai_unavailable",
                "원본 CSV를 읽을 수 없습니다.", fileId, uploadVersion);
        } catch (RuntimeException e) {
            log.error("분석 처리 실패: resultId={}", resultId, e);
            executionService.failEquipment(sessionId, resultId, "ai_unavailable",
                "분석 결과 처리 중 오류가 발생했습니다.", fileId, uploadVersion);
        }
    }
}
