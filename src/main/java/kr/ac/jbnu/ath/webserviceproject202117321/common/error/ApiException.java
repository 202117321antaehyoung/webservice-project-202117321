package kr.ac.jbnu.ath.webserviceproject202117321.common.error;

/**
 * 업무 규칙 위반처럼 "예상한 실패"를 알리는 예외.
 * 서비스·인터셉터에서 던지면 GlobalExceptionHandler가 {code, message} 응답으로 바꿔 준다.
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;

    public ApiException(ErrorCode errorCode) {
        this(errorCode, errorCode.defaultMessage());
    }

    public ApiException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
