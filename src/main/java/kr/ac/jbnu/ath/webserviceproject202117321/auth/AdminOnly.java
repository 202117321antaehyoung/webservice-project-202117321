package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 관리자(ADMIN)만 호출할 수 있는 API에 붙인다.
 * 역할은 토큰이 아니라 요청마다 DB에서 다시 확인하므로, 관리자에서 해제되면 바로 막힌다.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface AdminOnly {
}
