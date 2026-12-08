package com.plab.backend.user;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.response.ApiResponse;
import com.plab.backend.user.dto.LoginRequest;
import com.plab.backend.user.dto.LoginResponse;
import com.plab.backend.user.dto.SignupRequest;
import com.plab.backend.user.dto.SignupResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "인증")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class UserController {

    private static final CookieCsrfTokenRepository CSRF_TOKENS = CookieCsrfTokenRepository.withHttpOnlyFalse();

    private final UserService userService;
    private final SecurityContextRepository securityContextRepository;

    @Operation(summary = "현장 사용자 회원가입")
    @PostMapping(path = "/signup", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SignupResponse> signup(@Valid @RequestBody SignupRequest request, Principal principal) {
        if (principal != null) {
            throw new BusinessException(UserErrorCode.ALREADY_AUTHENTICATED);
        }
        return ApiResponse.of(userService.signup(request));
    }

    @Operation(summary = "이메일과 비밀번호로 로그인")
    @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request, Principal principal,
                                            HttpServletRequest servletRequest, HttpServletResponse servletResponse) {
        if (principal != null) {
            throw new BusinessException(UserErrorCode.ALREADY_AUTHENTICATED);
        }

        LoginResponse result = userService.login(request);
        var user = result.user();
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                user.email(), null, AuthorityUtils.createAuthorityList("ROLE_" + user.role().name()));
        var securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication);

        if (servletRequest.getSession(false) != null) {
            servletRequest.changeSessionId();
        }
        securityContextRepository.saveContext(securityContext, servletRequest, servletResponse);
        SecurityContextHolder.setContext(securityContext);
        // The next GET /api/auth/csrf issues a new token after login.
        CSRF_TOKENS.saveToken(null, servletRequest, servletResponse);

        return ApiResponse.of(result);
    }

    @Operation(summary = "현재 로그인한 사용자 정보 조회")
    @GetMapping("/me")
    public ApiResponse<LoginResponse> me(Principal principal) {
        return ApiResponse.of(userService.me(principal.getName()));
    }
}
