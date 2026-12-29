package com.ecommerce.project.user.internal.exception;
import com.ecommerce.project.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
@Getter
@RequiredArgsConstructor
public enum UserErrorCode implements ErrorCode {
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "인증에 실패했습니다."),
    INVALID_NEW_PASSWORD(HttpStatus.BAD_REQUEST, "새 비밀번호는 7자 이상 8자 이하여야 합니다."),
    DUPLICATE_USER(HttpStatus.CONFLICT, "이미 가입된 이메일과 역할입니다."),
    WITHDRAWN_EMAIL(HttpStatus.CONFLICT, "탈퇴 이력이 있는 이메일입니다.");
    private final HttpStatus status;
    private final String message;
}
