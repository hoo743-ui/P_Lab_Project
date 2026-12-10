package com.plab.backend.analysis;

import com.plab.backend.upload.AnalysisSession;
import com.plab.backend.upload.AnalysisSessionRepository;
import com.plab.backend.upload.UploadedFile;
import com.plab.backend.upload.UploadedFileRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AnalysisExecutionService {

    private final AnalysisSessionRepository sessionRepository;
    private final AnalysisResultRepository resultRepository;
    private final UploadedFileRepository uploadedFileRepository;

    @Transactional
    public void startSession(Long sessionId) {
        AnalysisSession session = lockSession(sessionId);
        session.startAnalysis();
    }

    @Transactional
    public void startEquipment(Long sessionId, Long resultId) {
        AnalysisSession session = lockSession(sessionId);
        if (session.getStatus() != AnalysisSession.Status.PROCESSING) {
            throw new IllegalStateException("분석 진행 중인 세션이 아닙니다.");
        }
        findResult(sessionId, resultId).startAnalysis();
    }

    @Transactional
    public void failEquipment(
        Long sessionId, Long resultId, String errorCode,
        String errorMessage, Long fileId, int uploadVersion
    ) {
        AnalysisSession session = lockSession(sessionId);
        if (session.getStatus() != AnalysisSession.Status.PROCESSING) {
            throw new IllegalStateException("분석 진행 중인 세션이 아닙니다.");
        }
        AnalysisResult result = findResult(sessionId, resultId);
        if (!"PROCESSING".equals(result.getStatus())) {
            throw new IllegalStateException("분석 진행 중인 호기가 아닙니다.");
        }
        if (!fileId.equals(result.getFileId())) {
            throw new IllegalStateException("분석 대상 파일이 일치하지 않습니다.");
        }
        result.failAnalysis(errorCode, errorMessage, fileId, uploadVersion);
    }

    @Transactional
    public void finishSession(Long sessionId) {
        AnalysisSession session = lockSession(sessionId);
        if (session.getStatus() != AnalysisSession.Status.PROCESSING) {
            throw new IllegalStateException("분석 진행 중인 세션이 아닙니다.");
        }
        List<AnalysisResult> results =
            resultRepository.findAllBySessionIdOrderByEquipmentIdAsc(sessionId);
        if (results.isEmpty()) {
            session.failAnalysis("analysis_failed", "분석 대상 호기가 없습니다.", null);
            return;
        }
        boolean allFinished = results.stream().allMatch(result ->
            "COMPLETED".equals(result.getStatus()) || "FAILED".equals(result.getStatus()));
        if (!allFinished) {
            throw new IllegalStateException("종료되지 않은 호기 분석이 있습니다.");
        }
        AnalysisResult failedResult = results.stream()
            .filter(result -> "FAILED".equals(result.getStatus()))
            .findFirst().orElse(null);
        if (failedResult != null) {
            session.failAnalysis(failedResult.getErrorCode(),
                failedResult.getErrorMessage(), failedResult.getFailedFileId());
            return;
        }
        session.completeAnalysis();
    }

    // 비동기 요청 거부 또는 작업 중 예상하지 못한 예외 복구.
    // afterCommit에서도 반드시 독립적인 트랜잭션으로 저장한다.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recoverSession(Long sessionId) {
        AnalysisSession session = lockSession(sessionId);
        if (session.getStatus() != AnalysisSession.Status.QUEUED
            && session.getStatus() != AnalysisSession.Status.PROCESSING) {
            return;
        }
        String errorCode = "ai_unavailable";
        String message = "분석 실행이 중단되었습니다.";
        List<AnalysisResult> results =
            resultRepository.findAllBySessionIdOrderByEquipmentIdAsc(sessionId);
        Long failedFileId = null;
        for (AnalysisResult result : results) {
            if (!"QUEUED".equals(result.getStatus())
                && !"PROCESSING".equals(result.getStatus())) {
                continue;
            }
            Long fileId = result.getFileId();
            int uploadVersion = uploadedFileRepository.findByIdAndSessionId(fileId, sessionId)
                .map(UploadedFile::getUploadVersion).orElse(0);
            // 기존 엔티티의 상태 전이 규칙을 지킨다.
            if ("QUEUED".equals(result.getStatus())) {
                result.startAnalysis();
            }
            result.failAnalysis(errorCode, message, fileId, uploadVersion);
            if (failedFileId == null) {
                failedFileId = fileId;
            }
        }
        session.failAnalysis(errorCode, message, failedFileId);
    }

    private AnalysisSession lockSession(Long sessionId) {
        return sessionRepository.findByIdForUpdate(sessionId)
            .orElseThrow(() -> new IllegalStateException("분석 세션이 없습니다."));
    }

    private AnalysisResult findResult(Long sessionId, Long resultId) {
        AnalysisResult result = resultRepository.findById(resultId)
            .orElseThrow(() -> new IllegalStateException("분석 결과가 없습니다."));
        if (!sessionId.equals(result.getSessionId())) {
            throw new IllegalStateException("분석 세션과 결과가 일치하지 않습니다.");
        }
        return result;
    }
}
