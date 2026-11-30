/**
 * [담당: 백엔드 A] 회원, 로그인, 로그아웃, 권한(USER/ADMIN).
 *
 * <p>로그인 성공 후 SecurityContextRepository.saveContext(...)로 세션에 저장한다.
 * 비밀번호는 PasswordEncoder(BCrypt)로 저장한다.
 */
package com.plab.backend.user;