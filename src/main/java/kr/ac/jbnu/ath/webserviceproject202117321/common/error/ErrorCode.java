package kr.ac.jbnu.ath.webserviceproject202117321.common.error;

import org.springframework.http.HttpStatus;

/**
 * 실패 응답 {@code {"code": ..., "message": ...}} 의 code 목록 (design.md 9장 "공통 에러 응답").
 * 화면은 code로 상황을 구분하고 message를 그대로 사용자에게 보여 준다.
 */
public enum ErrorCode {

    // 400: 입력 형식이나 값이 규칙에 맞지 않음
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    BAD_INPUT(HttpStatus.BAD_REQUEST, "요청 형식이 올바르지 않습니다."),
    DATE_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "선택할 수 없는 날짜입니다."),

    // 401: 로그인(인증) 문제
    TOKEN_REQUIRED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "로그인 정보가 올바르지 않습니다. 다시 로그인해 주세요."),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인해 주세요."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),

    // 403: 로그인은 했지만 역할이나 소유권이 없음
    FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없습니다."),

    // 404: 대상이 없음 (또는 볼 권한이 없는 비공개 대상)
    NOT_FOUND(HttpStatus.NOT_FOUND, "대상을 찾을 수 없습니다."),

    // 405, 415: 요청 방식 자체가 잘못됨
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "JSON 형식으로 보내 주세요."),

    // 409: 현재 상태에서 허용되지 않는 변경, 중복 요청
    STATE_CONFLICT(HttpStatus.CONFLICT, "현재 상태에서는 처리할 수 없습니다."),
    DUPLICATE(HttpStatus.CONFLICT, "이미 처리된 요청입니다. 새로고침 후 다시 확인해 주세요."),

    // 500: 예상하지 못한 서버 오류
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}
