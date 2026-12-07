package kr.ac.jbnu.ath.webserviceproject202117321.auth.dto;

/**
 * 로그인 성공 응답
 *
 * @param accessToken 이후 요청의 Authorization: Bearer 헤더에 넣을 토큰
 * @param tokenType   항상 "Bearer"
 * @param expiresIn   토큰 유효 시간(초)
 * @param user        로그인한 사용자 정보
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn, UserResponse user) {
}
