package com.plab.backend.global.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * API 문서: 서버 실행 후 /swagger-ui/index.html
 * 컨트롤러에 @Tag(name = "user"), 메서드에 @Operation(summary = "회원가입")을 붙이면 문서에 설명이 나온다.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI plabOpenApi() {
        return new OpenAPI().info(new Info()
                .title("P-Lab API")
                .description("응답 형식: 성공 {data}, 실패 {error:{code,message}}. JSON 필드는 snake_case. "
                        + "쓰기 요청은 GET /api/auth/csrf 후 X-XSRF-TOKEN 헤더 필요.")
                .version("v1"));
    }
}
