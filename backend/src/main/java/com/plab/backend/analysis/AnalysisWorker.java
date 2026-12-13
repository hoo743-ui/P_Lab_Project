
package com.plab.backend.analysis;

import com.plab.backend.global.client.AiClient;
import com.plab.backend.global.client.AiPredictResult;
import com.plab.backend.upload.CsvStorageService;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AnalysisWorker {

    private final AiClient aiClient;
    private final CsvStorageService csvStorageService;
    private final AnalysisResultService analysisResultService;

    public void analyze(
        Long sessionId,
        Long resultId,
        String filePath
    ) throws IOException {

        log.info(
            "AI 분석 시작: sessionId={}, resultId={}",
            sessionId,
            resultId
        );

        // 1. 저장된 원본 CSV 읽기
        byte[] csv = csvStorageService.read(filePath);

        if (csv.length == 0) {
            throw new IOException(
                "저장된 CSV 파일이 비어 있습니다."
            );
        }

        // 2. FastAPI 분석 요청
        AiPredictResult response = aiClient.predict(csv);

        // 3. AI 분석 결과 DB 저장
        analysisResultService.saveResult(
            sessionId,
            resultId,
            response
        );

        log.info(
            "AI 분석 완료: sessionId={}, resultId={}",
            sessionId,
            resultId
        );
    }
}
