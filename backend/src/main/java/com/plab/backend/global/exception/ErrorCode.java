package com.plab.backend.global.exception;

import org.springframework.http.HttpStatus;

/**
 * 오류 코드의 공통 모양. 응답은 { "error": { "code", "message" } }.
 *
 * <p>공용 코드는 {@link CommonErrorCode}에 있다.
 * 기능별 코드는 각 패키지에 enum을 따로 만들어 이 인터페이스를 구현한다.
 * 그러면 두 사람이 같은 파일을 고칠 일이 없다.
 *
 * <pre>
 * // user/UserErrorCode.java
 * public enum UserErrorCode implements ErrorCode {
 *     EMAIL_DUPLICATED(HttpStatus.CONFLICT, "user_email_duplicated", "이미 가입된 이메일입니다");
 *     ...
 * }
 * throw new BusinessException(UserErrorCode.EMAIL_DUPLICATED);
 * </pre>
 *
 * <p>code는 소문자 snake_case로 쓰고, 다른 enum과 겹치지 않게 도메인 단어를 앞에 붙인다.
 */
public interface ErrorCode {

    HttpStatus getStatus();

    String getCode();

    String getMessage();
}
