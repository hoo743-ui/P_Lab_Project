package com.plab.backend.global.config;

import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.global.security.SecurityErrorWriter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

/**
 * 공용 파일. 고칠 때는 이 파일만 담은 작은 PR로 올린다.
 *
 * - 로그인: 서버 세션. 로그인 API는 인증 성공 후 SecurityContext를 securityContextRepository로 저장한다.
 * - CSRF: 쿠키 XSRF-TOKEN 으로 내려주고, 프론트는 POST·PUT·PATCH·DELETE 요청에 헤더 X-XSRF-TOKEN 으로 보낸다.
 * - 권한: /api/admin/** 는 ADMIN만. 나머지는 로그인만 하면 된다.
 * - 세션은 Redis(spring-session)에 저장된다. 배포·재시작해도 로그인이 유지된다.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String[] PUBLIC_APIS = {
            "/api/health",
            "/api/auth/csrf",
            "/api/auth/signup",
            "/api/auth/login",
            "/api/health/deps"
    };

    // API 문서. 배포에서 끄려면 API_DOCS_ENABLED=false (application.yml)
    private static final String[] API_DOCS = {
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs/**"
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   SecurityErrorWriter errorWriter,
                                                   SecurityContextRepository securityContextRepository) throws Exception {
        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                .securityContext(context -> context.securityContextRepository(securityContextRepository))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                // REST API라 로그인 후 원래 페이지로 돌려보내는 요청 저장이 필요 없다 (불필요한 세션 생성 방지)
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((request, response, ex) ->
                                errorWriter.write(response, CommonErrorCode.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, ex) ->
                                errorWriter.write(response, ex instanceof CsrfException
                                        ? CommonErrorCode.CSRF_INVALID
                                        : CommonErrorCode.FORBIDDEN)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_APIS).permitAll()
                        .requestMatchers(API_DOCS).permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated());
        return http.build();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

