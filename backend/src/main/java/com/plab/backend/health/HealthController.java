package com.plab.backend.health;

import com.plab.backend.global.client.AiClient;
import com.plab.backend.global.response.ApiResponse;
import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * /api/health      : 서버가 떠 있는지
 * /api/health/deps : DB, Redis, AI 서버에 실제로 접속되는지 (연결 점검용)
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);

    private final DataSource dataSource;
    private final RedisConnectionFactory redisConnectionFactory;
    private final AiClient aiClient;

    public HealthController(DataSource dataSource,
                            RedisConnectionFactory redisConnectionFactory,
                            AiClient aiClient) {
        this.dataSource = dataSource;
        this.redisConnectionFactory = redisConnectionFactory;
        this.aiClient = aiClient;
    }

    @GetMapping("/health")
    public ApiResponse<Map<String, String>> health() {
        return ApiResponse.of(Map.of("status", "ok"));
    }

    @GetMapping("/health/deps")
    public ApiResponse<Map<String, String>> deps() {
        String db = check("db", this::pingDb);
        String redis = check("redis", this::pingRedis);
        String ai = aiClient.isHealthy() ? "ok" : "down";

        Map<String, String> result = new LinkedHashMap<>();
        result.put("db", db);
        result.put("redis", redis);
        result.put("ai", ai);
        result.put("status", db.equals("ok") && redis.equals("ok") && ai.equals("ok") ? "ok" : "degraded");
        return ApiResponse.of(result);
    }

    private boolean pingDb() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(2);
        }
    }

    private boolean pingRedis() {
        try (RedisConnection connection = redisConnectionFactory.getConnection()) {
            return "PONG".equalsIgnoreCase(connection.ping());
        }
    }

    private String check(String name, Check check) {
        try {
            return check.run() ? "ok" : "down";
        } catch (Exception e) {
            log.warn("{} 연결 실패: {}", name, e.getMessage());
            return "down";
        }
    }

    @FunctionalInterface
    private interface Check {
        boolean run() throws Exception;
    }
}