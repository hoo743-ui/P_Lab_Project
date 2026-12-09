
package com.plab.backend.analysis;

import com.plab.backend.analysis.dto.AnalysisStartRequest;
import com.plab.backend.analysis.dto.AnalysisStartResponse;
import com.plab.backend.upload.AnalysisSession;
import com.plab.backend.upload.AnalysisSessionRepository;
import com.plab.backend.upload.UploadedFile;
import com.plab.backend.upload.UploadedFileRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@RequiredArgsConstructor
public class AnalysisService {

    private final AnalysisSessionRepository sessionRepository;
    private final UploadedFileRepository uploadedFileRepository;
    private final AnalysisResultRepository resultRepository;
    private final AnalysisAsyncService asyncService;

    @Transactional
    public AnalysisStartResponse startAnalysis(
        AnalysisStartRequest request,
        Long userId
    ) {
        Long sessionId = request.uploadId();

        AnalysisSession session = sessionRepository
            .findByIdForUpdate(sessionId)
            .orElseThrow(() ->
                new IllegalArgumentException(
                    "업로드 세션을 찾을 수 없습니다."
                )
            );

        if (session.getStatus()
            == AnalysisSession.Status.UPLOADING) {

            prepareFirstAnalysis(sessionId);

        } else if (session.getStatus()
            == AnalysisSession.Status.FAILED) {

            prepareRetry(sessionId);

        } else {
            throw new IllegalStateException(
                "현재 상태에서는 분석을 시작할 수 없습니다."
            );
        }

        session.queue(userId);

        TransactionSynchronizationManager
            .registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCommit() {
                        asyncService.execute(sessionId);
                    }
                }
            );

        return new AnalysisStartResponse(
            sessionId,
            AnalysisSession.Status.QUEUED.name()
        );
    }

    // 최초 분석 준비
    private void prepareFirstAnalysis(Long sessionId) {

        List<UploadedFile> files =
            uploadedFileRepository
                .findAllBySessionId(sessionId);

        if (files.isEmpty()) {
            throw new IllegalStateException(
                "업로드된 CSV 파일이 없습니다."
            );
        }

        boolean allValid = files.stream()
            .allMatch(file ->
                file.getValidationStatus()
                    == UploadedFile.ValidationStatus.VALID
            );

        if (!allValid) {
            throw new IllegalStateException(
                "모든 CSV 파일이 검증을 통과해야 합니다."
            );
        }

        if (!resultRepository
            .findAllBySessionIdOrderByEquipmentIdAsc(
                sessionId
            ).isEmpty()) {

            throw new IllegalStateException(
                "이미 생성된 분석 결과가 있습니다."
            );
        }

        for (UploadedFile file : files) {

            AnalysisResult result = AnalysisResult.create(
                sessionId,
                file.getEquipmentId(),
                file.getId()
            );

            resultRepository.save(result);
        }
    }

    // 실패한 호기만 재분석 준비
    private void prepareRetry(Long sessionId) {

        List<AnalysisResult> results =
            resultRepository
                .findAllBySessionIdAndStatus(
                    sessionId,
                    "FAILED"
                );

        if (results.isEmpty()) {
            throw new IllegalStateException(
                "재시도할 분석 결과가 없습니다."
            );
        }

        for (AnalysisResult result : results) {

            UploadedFile file = uploadedFileRepository
                .findBySessionIdAndEquipmentId(
                    sessionId,
                    result.getEquipmentId()
                )
                .orElseThrow(() ->
                    new IllegalStateException(
                        "재분석 대상 CSV가 없습니다."
                    )
                );

            if (!canRetry(result, file)) {
                throw new IllegalStateException(
                    "재분석하려면 실패 이후 CSV를 다시 "
                        + "업로드하고 검증을 통과해야 합니다."
                );
            }

            result.queueRetry(file.getId());
        }
    }

    // 재시도 가능 여부 확인
    public boolean canRetry(
        AnalysisResult result,
        UploadedFile file
    ) {
        if (result == null || file == null) {
            return false;
        }

        if (!"FAILED".equals(result.getStatus())) {
            return false;
        }

        if (!result.getSessionId().equals(
            file.getSessionId()
        )) {
            return false;
        }

        if (!result.getEquipmentId().equals(
            file.getEquipmentId()
        )) {
            return false;
        }

        if (file.getValidationStatus()
            != UploadedFile.ValidationStatus.VALID) {
            return false;
        }

        Long failedFileId = result.getFailedFileId();
        Integer failedVersion =
            result.getFailedUploadVersion();

        if (failedFileId == null
            || failedVersion == null) {
            return false;
        }

        if (!file.getId().equals(failedFileId)) {
            return true;
        }

        return file.getUploadVersion() > failedVersion;
    }
}
