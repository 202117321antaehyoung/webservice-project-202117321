package kr.ac.jbnu.ath.webserviceproject202117321.auth.jwt;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * JWT(HS256) 발급·검사.
 *
 * <p>과제 1 {@code AuthService}의 {@code issueToken}·{@code currentUserId} 코드를 가져와서 토큰 처리만 이 클래스로 분리했다.
 * <ul>
 *   <li>가져온 것: jjwt 라이브러리, 64자리 16진수 키를 32바이트로 바꿔 쓰는 방식, HS256 서명,
 *       iss·aud 필수 검증(requireIssuer·requireAudience), 만료(TOKEN_EXPIRED)와 그 밖의 오류(INVALID_TOKEN) 구분</li>
 *   <li>바꾼 것: jjwt 0.13 권장 API로 교체(setSubject → subject 등), 발급자·대상·유효 시간을 설정값으로 뺌,
 *       발급 시각(iat) 추가, Clock 주입(과제 1에서는 만료 테스트 때 코드를 3초로 고쳤다 되돌렸지만, 이제는 테스트에서 시계만 돌림),
 *       잡는 예외를 Exception 전체에서 JWT 관련 예외로 좁힘(프로그램 버그가 "잘못된 토큰"으로 가려지지 않게)</li>
 * </ul>
 * 역할(USER/ADMIN)은 토큰에 넣지 않는다. 요청마다 DB에서 다시 확인한다 (AuthInterceptor).
 */
@Component
public class JwtProvider {

    private final JwtProperties properties;
    private final SecretKey key;
    private final Clock clock;
    private final JwtParser parser;

    public JwtProvider(JwtProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.key = Keys.hmacShaKeyFor(properties.secretBytes()); // 64자리 16진수 → 32바이트 키 (과제 1과 같은 방식)
        this.parser = Jwts.parser()
                .verifyWith(key)                         // 서명 검증: 다른 키로 만들었거나 내용을 고친 토큰 거절
                .requireIssuer(properties.issuer())      // iss 검증
                .requireAudience(properties.audience())  // aud 검증
                .clock(() -> Date.from(clock.instant())) // 만료 판단의 "지금"을 우리 Clock에서 가져옴
                .build();
    }

    /** 로그인에 성공한 사용자에게 토큰을 발급한다 */
    public IssuedToken issue(long userId) {
        Instant now = clock.instant();
        Duration ttl = Duration.ofMinutes(properties.ttlMinutes());
        Instant expiresAt = now.plus(ttl);

        String token = Jwts.builder()
                .subject(Long.toString(userId))              // 누구인지 (sub)
                .issuer(properties.issuer())                 // 누가 발급했는지 (iss)
                .audience().add(properties.audience()).and() // 누가 쓸 건지 (aud)
                .issuedAt(Date.from(now))                    // 언제 발급했는지 (iat)
                .expiration(Date.from(expiresAt))            // 언제 만료되는지 (exp)
                .signWith(key, Jwts.SIG.HS256)               // 비밀키로 서명
                .compact();
        return new IssuedToken(token, expiresAt, ttl.toSeconds());
    }

    /**
     * 토큰을 검사하고 사용자 번호를 돌려준다.
     * jjwt가 서명 → 만료 → iss·aud 순서로 검사하며, "alg": "none" 같은 서명 없는 토큰은 기본으로 거절한다.
     *
     * @throws ApiException TOKEN_EXPIRED(만료) 또는 INVALID_TOKEN(위조·형식 오류·iss/aud 불일치)
     */
    public long parseUserId(String token) {
        try {
            Claims claims = parser.parseSignedClaims(token).getPayload();
            long userId = Long.parseLong(claims.getSubject());
            if (userId <= 0) {
                throw new ApiException(ErrorCode.INVALID_TOKEN);
            }
            return userId;
        } catch (ExpiredJwtException e) {
            throw new ApiException(ErrorCode.TOKEN_EXPIRED);
        } catch (JwtException | IllegalArgumentException e) {
            // JwtException: 서명 불일치, 형식 오류, 지원하지 않는 알고리즘, iss·aud 불일치
            // IllegalArgumentException: 빈 토큰, 숫자가 아닌 sub (NumberFormatException 포함)
            throw new ApiException(ErrorCode.INVALID_TOKEN);
        }
    }
}
