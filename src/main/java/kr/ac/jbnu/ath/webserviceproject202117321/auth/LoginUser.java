package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 컨트롤러 매개변수에 붙이면 인터셉터가 확인한 로그인 사용자(AuthUser)가 들어온다.
 * 예: {@code public UserResponse me(@LoginUser AuthUser user)}
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface LoginUser {

    /** false면 비로그인일 때 null이 들어온다 (@PublicApi 메서드에서 "로그인했으면 추가 정보"를 줄 때 사용) */
    boolean required() default true;
}
