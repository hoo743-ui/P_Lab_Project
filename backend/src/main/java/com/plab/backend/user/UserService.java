package com.plab.backend.user;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.user.dto.LoginRequest;
import com.plab.backend.user.dto.LoginResponse;
import com.plab.backend.user.dto.SignupRequest;
import com.plab.backend.user.dto.SignupResponse;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private static final String EMAIL_UNIQUE_KEY = "uq_users_email";
    private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public SignupResponse signup(SignupRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT, "비밀번호는 UTF-8 기준 72바이트 이하여야 합니다");
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new BusinessException(UserErrorCode.EMAIL_DUPLICATED);
        }

        String passwordHash = passwordEncoder.encode(request.password());
        User user = User.register(request.email(), passwordHash, request.name());
        try {
            // Flush here so a concurrent insert is handled before the transaction commits.
            return SignupResponse.from(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            if (isEmailUniqueViolation(exception)) {
                throw new BusinessException(UserErrorCode.EMAIL_DUPLICATED);
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new BusinessException(UserErrorCode.INVALID_CREDENTIALS));
        if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException(UserErrorCode.INVALID_CREDENTIALS);
        }
        if (!user.getRole().name().equals(request.expectedRole())) {
            throw new BusinessException(UserErrorCode.LOGIN_ROLE_MISMATCH);
        }
        return LoginResponse.from(user);
    }

    @Transactional(readOnly = true)
    public LoginResponse me(String email) {
        return userRepository.findByEmail(email)
                .map(LoginResponse::from)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }

    /** Returns the names of existing users keyed by ID. */
    @Transactional(readOnly = true)
    public Map<Long, UserName> findNamesByIds(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(userIds).stream()
                .map(user -> new UserName(user.getId(), user.getName()))
                .collect(Collectors.toUnmodifiableMap(UserName::id, Function.identity()));
    }

    public record UserName(Long id, String name) {
    }

    @Transactional(readOnly = true)
    public Map<Long, UserProfile> findProfilesByIds(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(userIds).stream()
                .map(user -> new UserProfile(user.getId(), user.getName(), user.getRole()))
                .collect(Collectors.toUnmodifiableMap(UserProfile::id, Function.identity()));
    }

    public record UserProfile(Long id, String name, User.Role role) {
    }

    private static boolean isEmailUniqueViolation(DataIntegrityViolationException exception) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                String constraint = violation.getConstraintName();
                return EMAIL_UNIQUE_KEY.equals(constraint) || ("users." + EMAIL_UNIQUE_KEY).equals(constraint);
            }
        }
        return false;
    }
}
