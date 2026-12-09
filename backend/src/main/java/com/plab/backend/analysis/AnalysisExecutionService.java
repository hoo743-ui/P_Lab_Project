
package com.plab.backend.analysis;

import com.plab.backend.upload.AnalysisSession;
import com.plab.backend.upload.AnalysisSessionRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AnalysisExecutionService {

    private final AnalysisSessionRepository sessionRepository;
    private final AnalysisResultRepository resultRepository;

    // 분석 세션 실행 시작
    @Transactional
    public void startSession(Long sessionId) {

        AnalysisSession session = lockSession(sessionId);

        session.startAnalysis();
    }

    // 개별 호기 분석 시작
    @Transactional
    public void startEquipment(
        Long sessionId,
        Long resultId
    ) {
        AnalysisSession session = lockSession(sessionId);

        if (session.getStatus()
            != AnalysisSession.Status.PROCESSING) {

            throw new IllegalStateException(
                "분석 진행 중인 세션이 아닙니다."
            );
        }

        AnalysisResult result =
            findResult(sessionId, resultId);

        result.startAnalysis();
    }

    // 개별 호기 분석 실패 처리
    @Transactional
    public void failEquipment(
        Long sessionId,
        Long resultId,
        String errorCode,
        String errorMessage,
        Long fileId,
        int uploadVersion
    ) {
        AnalysisSession session = lockSession(sessionId);

        if (session.getStatus()
            != AnalysisSession.Status.PROCESSING) {

            throw new IllegalStateException(
                "분석 진행 중인 세션이 아닙니다."
            );
        }

        AnalysisResult result =
            findResult(sessionId, resultId);

        if (!"PROCESSING".equals(result.getStatus())) {
            throw new IllegalStateException(
                "분석 진행 중인 호기가 아닙니다."
            );
        }

        if (!fileId.equals(result.getFileId())) {
            throw new IllegalStateException(
                "분석 대상 파일이 일치하지 않습니다."
            );
        }

        result.failAnalysis(
            errorCode,
            errorMessage,
            fileId,
            uploadVersion
        );
    }

    // 전체 호기 분석 종료 후 세션 상태 결정
    @Transactional
    public void finishSession(Long sessionId) {

        AnalysisSession session = lockSession(sessionId);

        if (session.getStatus()
            != AnalysisSession.Status.PROCESSING) {

            throw new IllegalStateException(
                "분석 진행 중인 세션이 아닙니다."
            );
        }

        List<AnalysisResult> results =
            resultRepository
                .findAllBySessionIdOrderByEquipmentIdAsc(
                    sessionId
                );

        if (results.isEmpty()) {
            session.failAnalysis(
                "analysis_failed",
                "분석 대상 호기가 없습니다.",
                null
            );
            return;
        }

        boolean allFinished = results.stream()
            .allMatch(result ->
                "COMPLETED".equals(result.getStatus())
                    || "FAILED".equals(result.getStatus())
            );

        if (!allFinished) {
            return;
        }

        AnalysisResult failedResult = results.stream()
            .filter(result ->
                "FAILED".equals(result.getStatus())
            )
            .findFirst()
            .orElse(null);

        if (failedResult != null) {

            session.failAnalysis(
                failedResult.getErrorCode(),
                failedResult.getErrorMessage(),
                failedResult.getFailedFileId()
            );

            return;
        }

        session.completeAnalysis();
    }

    // 분석 세션 쓰기 잠금
    private AnalysisSession lockSession(Long sessionId) {

        return sessionRepository
            .findByIdForUpdate(sessionId)
            .orElseThrow(() ->
                new IllegalStateException(
                    "분석 세션이 없습니다."
                )
            );
    }

    // 분석 결과 조회 및 세션 일치 여부 검증
    private AnalysisResult findResult(
        Long sessionId,
        Long resultId
    ) {
        AnalysisResult result =
            resultRepository.findById(resultId)
                .orElseThrow(() ->
                    new IllegalStateException(
                        "분석 결과가 없습니다."
                    )
                );

        if (!sessionId.equals(result.getSessionId())) {
            throw new IllegalStateException(
                "분석 세션과 결과가 일치하지 않습니다."
            );
        }

        return result;
    }
}
