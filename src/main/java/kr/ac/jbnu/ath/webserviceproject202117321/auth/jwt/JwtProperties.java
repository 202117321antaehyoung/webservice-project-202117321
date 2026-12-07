package kr.ac.jbnu.ath.webserviceproject202117321.auth.jwt;

import java.util.HexFormat;
import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 설정값 (application.properties 의 app.jwt.*).
 * 운영에서는 비밀키를 JWT_SECRET 환경변수로만 받는다 (application-prod.properties).
 *
 * @param secret     HMAC-SHA256 서명 키. 64자리 16진수(32바이트). 예: openssl rand -hex 32
 * @param issuer     발급자(iss). 이 서버가 만든 토큰인지 확인할 때 사용
 * @param audience   대상(aud). 이 서비스용으로 만든 토큰인지 확인할 때 사용
 * @param ttlMinutes 로그인 유지 시간(분)
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, String issuer, String audience, long ttlMinutes) {

    private static final Pattern HEX_64 = Pattern.compile("^[0-9a-fA-F]{64}$");
    private static final long MAX_TTL_MINUTES = 7 * 24 * 60;

    /** 설정이 잘못되면 앱이 아예 시작하지 않게 한다 (.env.example의 예시 값을 그대로 둔 경우 포함) */
    public JwtProperties {
        if (secret == null || !HEX_64.matcher(secret).matches()) {
            throw new IllegalStateException("JWT_SECRET은 64자리 16진수여야 합니다. 예: openssl rand -hex 32");
        }
        if (issuer == null || issuer.isBlank() || audience == null || audience.isBlank()) {
            throw new IllegalStateException("app.jwt.issuer와 app.jwt.audience를 설정해야 합니다.");
        }
        if (ttlMinutes < 1 || ttlMinutes > MAX_TTL_MINUTES) {
            throw new IllegalStateException("JWT_TTL_MINUTES는 1~" + MAX_TTL_MINUTES + " 사이여야 합니다.");
        }
    }

    public byte[] secretBytes() {
        return HexFormat.of().parseHex(secret);
    }

    /** 로그 등에 비밀키가 찍히지 않도록 가린다 */
    @Override
    public String toString() {
        return "JwtProperties[issuer=" + issuer + ", audience=" + audience
                + ", ttlMinutes=" + ttlMinutes + ", secret=****]";
    }
}
