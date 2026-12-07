package kr.ac.jbnu.ath.webserviceproject202117321.common.error;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 모든 실패를 {code, message} 형식으로 바꿔 주는 곳.
 * 화면은 message를 그대로 보여 주므로, 안내문의 "실패 이유 안내" 요구사항이 여기서 한 번에 지켜진다.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 서비스·인터셉터가 던진 업무 규칙 위반 */
    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiError> handleApi(ApiException e) {
        return respond(e.errorCode(), e.getMessage());
    }

    /** @Valid 요청 본문 검증 실패 (예: 이메일 형식, 비밀번호 길이) */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> handleBodyValidation(MethodArgumentNotValidException e) {
        return respond(ErrorCode.VALIDATION_FAILED, fieldMessages(e.getBindingResult().getFieldErrors()));
    }

    /** 주소·쿼리 값 검증 실패 (@RequestParam 등에 붙인 검증) */
    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ApiError> handleParameterValidation(HandlerMethodValidationException e) {
        String message = e.getAllErrors().stream()
                .map(MessageSourceResolvable::getDefaultMessage)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.joining("\n"));
        return respond(ErrorCode.VALIDATION_FAILED,
                message.isBlank() ? ErrorCode.VALIDATION_FAILED.defaultMessage() : message);
    }

    /** JSON이 깨졌거나, 숫자 자리에 글자가 오는 등 형식 자체가 잘못됨 */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            ServletRequestBindingException.class})
    ResponseEntity<ApiError> handleBadInput(Exception e) {
        return respond(ErrorCode.BAD_INPUT, ErrorCode.BAD_INPUT.defaultMessage());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiError> handleMethodNotAllowed(HttpRequestMethodNotSupportedException e) {
        return respond(ErrorCode.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED.defaultMessage());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiError> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException e) {
        return respond(ErrorCode.UNSUPPORTED_MEDIA_TYPE, ErrorCode.UNSUPPORTED_MEDIA_TYPE.defaultMessage());
    }

    /** 없는 주소 */
    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiError> handleNoResource(NoResourceFoundException e) {
        return respond(ErrorCode.NOT_FOUND, "요청한 주소를 찾을 수 없습니다.");
    }

    /**
     * DB 제약 위반. 대부분은 동시에 들어온 중복 요청을 유니크 제약이 막은 경우다.
     * 이 예외가 나면 트랜잭션 전체가 되돌려지므로 데이터는 요청 전 상태 그대로다.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException e) {
        var known = ConstraintMessages.find(e);
        if (known.isPresent()) {
            return respond(ErrorCode.DUPLICATE, known.get());
        }
        if (ConstraintMessages.isUniqueViolation(e)) {
            return respond(ErrorCode.DUPLICATE, ErrorCode.DUPLICATE.defaultMessage());
        }
        log.warn("DB 제약 위반: {}", e.getMostSpecificCause().getMessage());
        return respond(ErrorCode.STATE_CONFLICT, "데이터 규칙에 맞지 않아 처리하지 못했습니다.");
    }

    /** 같은 데이터를 동시에 바꾸려다 잠금을 얻지 못한 경우 */
    @ExceptionHandler(ConcurrencyFailureException.class)
    ResponseEntity<ApiError> handleConcurrency(ConcurrencyFailureException e) {
        return respond(ErrorCode.STATE_CONFLICT, "다른 요청을 처리하는 중입니다. 잠시 후 다시 시도해 주세요.");
    }

    /** 그 밖의 모든 예외 */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> handleOthers(Exception e) {
        // 스프링이 이미 4xx로 판단한 요청 오류는 그 상태 코드를 그대로 쓴다
        if (e instanceof org.springframework.web.ErrorResponse springError
                && springError.getStatusCode().is4xxClientError()) {
            return ResponseEntity.status(springError.getStatusCode())
                    .body(ApiError.of(ErrorCode.BAD_INPUT, ErrorCode.BAD_INPUT.defaultMessage()));
        }
        log.error("처리하지 못한 예외", e);
        return respond(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.defaultMessage());
    }

    private static ResponseEntity<ApiError> respond(ErrorCode code, String message) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(code.status());
        if (code.status() == HttpStatus.UNAUTHORIZED) {
            // 과제 1 Errors와 같은 처리: 401이면 "Bearer 토큰으로 인증하는 API"임을 표준 헤더로 알림
            response.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        return response.body(ApiError.of(code, message));
    }

    /**
     * 칸마다 안내 문구를 한 줄씩 만든다.
     * 한 칸이 여러 규칙에 동시에 걸리면(빈 값 → NotBlank와 Pattern 둘 다) 우선순위가 높은 하나만 보여 준다.
     */
    private static String fieldMessages(List<FieldError> errors) {
        Map<String, FieldError> firstByField = new TreeMap<>();
        for (FieldError error : errors) {
            firstByField.merge(error.getField(), error,
                    (kept, candidate) -> priority(candidate) < priority(kept) ? candidate : kept);
        }
        return firstByField.values().stream()
                .map(FieldError::getDefaultMessage)
                .filter(Objects::nonNull)
                .collect(Collectors.joining("\n"));
    }

    private static int priority(FieldError error) {
        String code = error.getCode() == null ? "" : error.getCode();
        return switch (code) {
            case "NotBlank", "NotNull", "NotEmpty" -> 0;
            case "Size" -> 1;
            case "Email" -> 2;
            case "Pattern" -> 3;
            default -> 4;
        };
    }
}
