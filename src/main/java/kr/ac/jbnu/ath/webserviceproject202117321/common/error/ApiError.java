package kr.ac.jbnu.ath.webserviceproject202117321.common.error;

/**
 * 모든 실패 응답의 본문. 예: {@code {"code": "STATE_CONFLICT", "message": "오늘 일차는 이미 완료했습니다."}}
 */
public record ApiError(String code, String message) {

    public static ApiError of(ErrorCode errorCode, String message) {
        return new ApiError(errorCode.name(), message);
    }
}
