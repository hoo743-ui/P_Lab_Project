package com.plab.backend.global.security;

import com.plab.backend.global.response.ApiResponse;
import java.util.Map;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * CSRF 토큰 조회. 호출하면 쿠키 XSRF-TOKEN 도 같이 내려간다.
 * 프론트는 로그인 전에 한 번 호출하고, 이후 쓰기 요청에 헤더 X-XSRF-TOKEN 으로 보낸다.
 */
@RestController
@RequestMapping("/api/auth")
public class CsrfController {

    @GetMapping("/csrf")
    public ApiResponse<Map<String, String>> csrf(CsrfToken token) {
        return ApiResponse.of(Map.of(
                "header_name", token.getHeaderName(),
                "token", token.getToken()));
    }
}