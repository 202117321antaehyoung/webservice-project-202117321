package kr.ac.jbnu.ath.webserviceproject202117321.auth.jwt;

import java.time.Instant;

/**
 * 발급한 토큰과 만료 정보
 *
 * @param value            "헤더.내용.서명" 형식의 JWT 문자열
 * @param expiresAt        만료 시각
 * @param expiresInSeconds 발급 시점부터 만료까지 남은 초
 */
public record IssuedToken(String value, Instant expiresAt, long expiresInSeconds) {
}
