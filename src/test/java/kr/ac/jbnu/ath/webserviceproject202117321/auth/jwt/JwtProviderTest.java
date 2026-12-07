package kr.ac.jbnu.ath.webserviceproject202117321.auth.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;

import kr.ac.jbnu.ath.webserviceproject202117321.common.config.TimeConfig;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.support.MutableClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** JWT 발급·검사 단위 테스트 (스프링 없이 JwtProvider만 직접 만들어 검사) */
@DisplayName("JWT 발급·검사")
class JwtProviderTest {

    private static final String KEY = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff";
    private static final String OTHER_KEY = "ffeeddccbbaa99887766554433221100ffeeddccbbaa99887766554433221100";
    private static final String ISSUER = "routine-swap";
    private static final String AUDIENCE = "routine-swap-web";

    private final MutableClock clock = new MutableClock(LocalDateTime.of(2026, 12, 7, 9, 0), TimeConfig.ZONE);
    private final JwtProvider provider = provider(KEY, ISSUER, AUDIENCE);

    @Test
    @DisplayName("정상: 발급한 토큰을 검사하면 사용자 번호가 그대로 나오고, 유효 시간은 120분")
    void issueAndParse() {
        IssuedToken token = provider.issue(42L);

        assertThat(provider.parseUserId(token.value())).isEqualTo(42L);
        assertThat(token.expiresInSeconds()).isEqualTo(7200);
        assertThat(token.value().split("\\.")).hasSize(3);
    }

    @Test
    @DisplayName("위조: 다른 비밀키로 서명한 토큰은 INVALID_TOKEN")
    void otherKeyIsRejected() {
        String forged = provider(OTHER_KEY, ISSUER, AUDIENCE).issue(42L).value();

        assertError(forged, ErrorCode.INVALID_TOKEN);
    }

    @Test
    @DisplayName("위조: 같은 키라도 발급자(iss)나 대상(aud)이 다르면 INVALID_TOKEN")
    void wrongIssuerOrAudienceIsRejected() {
        assertError(provider(KEY, "other-service", AUDIENCE).issue(42L).value(), ErrorCode.INVALID_TOKEN);
        assertError(provider(KEY, ISSUER, "other-client").issue(42L).value(), ErrorCode.INVALID_TOKEN);
    }

    @Test
    @DisplayName("위조: 헤더의 알고리즘을 none으로 바꿔 서명 검사를 건너뛰려 하면 INVALID_TOKEN")
    void algNoneIsRejected() {
        String[] parts = provider.issue(42L).value().split("\\.");
        String noneHeader = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

        assertError(noneHeader + "." + parts[1] + ".AAAA", ErrorCode.INVALID_TOKEN);
    }

    @Test
    @DisplayName("만료: 만료 1초 전까지는 통과, 만료 시각이 지나면 TOKEN_EXPIRED")
    void expiry() {
        String token = provider.issue(42L).value();

        clock.advance(Duration.ofMinutes(120).minusSeconds(1));
        assertThat(provider.parseUserId(token)).isEqualTo(42L);

        clock.advance(Duration.ofSeconds(2));
        assertError(token, ErrorCode.TOKEN_EXPIRED);
    }

    @Test
    @DisplayName("위조: 서명 부분만 다른 값으로 바꾸면 INVALID_TOKEN")
    void tamperedSignatureIsRejected() {
        String[] parts = provider.issue(42L).value().split("\\.");
        String tampered = parts[0] + "." + parts[1] + "." + new StringBuilder(parts[2]).reverse();

        assertError(tampered, ErrorCode.INVALID_TOKEN);
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"", "abc", "a.b", "a.b.c.d", "!!!.@@@.###", "e30.e30.", "e30.e30.e30"})
    @DisplayName("형식 오류: JWT 형식이 아닌 문자열은 INVALID_TOKEN")
    void malformedTokens(String token) {
        assertError(token, ErrorCode.INVALID_TOKEN);
    }

    @Test
    @DisplayName("설정 오류: JWT_SECRET이 64자리 16진수가 아니면(.env.example 예시 값 그대로 포함) 시작 단계에서 실패")
    void secretMustBe64Hex() {
        assertThatThrownBy(() -> new JwtProperties("CHANGE_ME_64_HEX_CHARACTERS", ISSUER, AUDIENCE, 120))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("64자리 16진수");
        assertThatThrownBy(() -> new JwtProperties(KEY.substring(2), ISSUER, AUDIENCE, 120))
                .isInstanceOf(IllegalStateException.class);
        assertThat(new JwtProperties(KEY, ISSUER, AUDIENCE, 120).toString()).doesNotContain(KEY);
    }

    private JwtProvider provider(String key, String issuer, String audience) {
        return new JwtProvider(new JwtProperties(key, issuer, audience, 120), clock);
    }

    private void assertError(String token, ErrorCode expected) {
        assertThatThrownBy(() -> provider.parseUserId(token))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).errorCode())
                .isEqualTo(expected);
    }
}
