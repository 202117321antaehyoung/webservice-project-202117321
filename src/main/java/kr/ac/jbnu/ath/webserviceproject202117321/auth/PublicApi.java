package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 로그인 없이 호출할 수 있는 API에 붙인다.
 * 이 표시가 없는 /api/** 는 모두 로그인이 필요하다. 새 API를 만들 때 깜빡해도 "막힌 쪽"이 기본값이 되게 한 것.
 * 공개 API에 잘못되거나 만료된 토큰이 오면 오류 대신 비로그인으로 처리한다.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface PublicApi {
}
