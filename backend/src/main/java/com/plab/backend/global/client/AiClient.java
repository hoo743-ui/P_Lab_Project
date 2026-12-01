package com.plab.backend.global.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import java.io.IOException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * FastAPI(AI 서버) 호출. 내부망 주소(AI_SERVER_URL)로만 부른다.
 *
 * - 400: CSV가 AI 검사에서 거부됨 → CSV_INVALID (AI가 준 메시지를 그대로 전달)
 * - 401, 415, 5xx, 연결 실패, 시간 초과 → AI_UNAVAILABLE
 */
@Component
public class AiClient {

    private static final Logger log = LoggerFactory.getLogger(AiClient.class);
    private static final MediaType TEXT_CSV = MediaType.parseMediaType("text/csv");

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public AiClient(RestClient.Builder builder,
                    ObjectMapper objectMapper,
                    @Value("${ai.server-url}") String serverUrl,
                    @Value("${ai.internal-token:}") String internalToken,
                    @Value("${ai.connect-timeout:3s}") Duration connectTimeout,
                    @Value("${ai.read-timeout:120s}") Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);

        RestClient.Builder b = builder.baseUrl(serverUrl).requestFactory(factory);
        if (!internalToken.isBlank()) {
            b = b.defaultHeader("X-Internal-Token", internalToken);
        }
        this.restClient = b.build();
        this.objectMapper = objectMapper;
    }

    /** 하루치 CSV를 그대로 보내고 분석 결과를 받는다. */
    public AiPredictResult predict(byte[] csv) {
        try {
            AiResponse<AiPredictResult> response = restClient.post()
                    .uri("/internal/predict")
                    .contentType(TEXT_CSV)
                    .body(csv)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (request, res) -> {
                        if (res.getStatusCode().value() == 400) {
                            throw new BusinessException(CommonErrorCode.CSV_INVALID, readAiMessage(res));
                        }
                        log.error("AI 서버가 요청을 거부함: {} {}", res.getStatusCode(), readAiMessage(res));
                        throw new BusinessException(CommonErrorCode.AI_UNAVAILABLE);
                    })
                    .body(new ParameterizedTypeReference<AiResponse<AiPredictResult>>() {});

            if (response == null || response.data() == null) {
                throw new BusinessException(CommonErrorCode.AI_UNAVAILABLE, "AI 서버 응답이 비어 있습니다");
            }
            return response.data();
        } catch (BusinessException e) {
            throw e;
        } catch (RestClientException e) {
            log.warn("AI 서버 호출 실패: {}", e.getMessage());
            throw new BusinessException(CommonErrorCode.AI_UNAVAILABLE);
        }
    }

    /** AI 서버가 떠 있는지 확인한다. */
    public boolean isHealthy() {
        try {
            restClient.get().uri("/internal/health").retrieve().toBodilessEntity();
            return true;
        } catch (RestClientException e) {
            return false;
        }
    }

    private String readAiMessage(ClientHttpResponse res) {
        try {
            JsonNode message = objectMapper.readTree(res.getBody()).path("error").path("message");
            return message.isMissingNode() ? "AI 서버가 입력을 거부했습니다" : message.asText();
        } catch (IOException e) {
            return "AI 서버가 입력을 거부했습니다";
        }
    }

    public record AiResponse<T>(T data) {
    }
}