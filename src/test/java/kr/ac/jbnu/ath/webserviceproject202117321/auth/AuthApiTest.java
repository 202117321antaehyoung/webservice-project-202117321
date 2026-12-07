package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import kr.ac.jbnu.ath.webserviceproject202117321.support.TestSupportConfig;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 회원가입·로그인·내 정보 API 테스트.
 * 각 테스트 이름은 "검증 상황: 준비 → 동작 → 예상 결과" 순서로 적었다 (보고서 04장 표의 재료).
 */
@DisplayName("회원가입·로그인 API")
class AuthApiTest extends ApiTestSupport {

    @Autowired
    private PasswordEncoder passwordEncoder;

    // ───────────── 회원가입 ─────────────

    @Test
    @DisplayName("정상: 회원가입하면 201, 이메일은 소문자로 저장, 비밀번호는 BCrypt 해시로만 저장되고 응답에 나오지 않음")
    void signupSuccess() throws Exception {
        signup("Tae@Example.com", PASSWORD, "태형")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("tae@example.com"))
                .andExpect(jsonPath("$.nickname").value("태형"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        User saved = userRepository.findByEmail("tae@example.com").orElseThrow();
        assertThat(saved.getPasswordHash()).startsWith("$2").isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, saved.getPasswordHash())).isTrue();
        assertThat(saved.getCreatedAt()).isEqualTo(TestSupportConfig.DEFAULT_NOW);
    }

    @ParameterizedTest(name = "{3} ← email={0}, password={1}, nickname={2}")
    @MethodSource("invalidSignups")
    @DisplayName("입력 오류: 형식이 틀리면 400 VALIDATION_FAILED와 이유를 안내하고 저장하지 않음")
    void signupInvalidInput(String email, String password, String nickname, String expectedMessage) throws Exception {
        signup(email, password, nickname)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(containsString(expectedMessage)));

        assertThat(userRepository.count()).isZero();
    }

    static Stream<Arguments> invalidSignups() {
        return Stream.of(
                arguments("", PASSWORD, "태형", "이메일을 입력"),
                arguments("not-an-email", PASSWORD, "태형", "이메일 형식"),
                arguments("tae@example", PASSWORD, "태형", "이메일 형식"),
                arguments("tae@example.com", "short1", "태형", "8~64자"),
                arguments("tae@example.com", "onlyletters", "태형", "영문과 숫자"),
                arguments("tae@example.com", "12345678", "태형", "영문과 숫자"),
                arguments("tae@example.com", PASSWORD, "", "닉네임을 입력"),
                arguments("tae@example.com", PASSWORD, "태", "2~12자"),
                arguments("tae@example.com", PASSWORD, "태 형", "2~12자"),
                arguments("tae@example.com", PASSWORD, "닉네임이너무길어요열세글자", "2~12자")
        );
    }

    @Test
    @DisplayName("입력 오류: 비밀번호가 72바이트를 넘으면(한글 24자 + a1 = 74바이트) 400, 저장하지 않음")
    void signupPasswordOver72Bytes() throws Exception {
        String longKoreanPassword = "가".repeat(24) + "a1";

        signup("tae@example.com", longKoreanPassword, "태형")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(containsString("72바이트")));

        assertThat(userRepository.count()).isZero();
    }

    @Test
    @DisplayName("중복 요청: 대소문자만 다른 이메일로 다시 가입하면 409 DUPLICATE, 1명만 저장")
    void signupDuplicateEmail() throws Exception {
        signup("tae@example.com", PASSWORD, "태형").andExpect(status().isCreated());

        signup("TAE@example.com", PASSWORD, "다른사람")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"))
                .andExpect(jsonPath("$.message").value("이미 가입된 이메일입니다."));

        assertThat(userRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("중복 요청: 대소문자만 다른 닉네임으로 가입하면 409 DUPLICATE, 1명만 저장")
    void signupDuplicateNickname() throws Exception {
        signup("a@example.com", PASSWORD, "Routine").andExpect(status().isCreated());

        signup("b@example.com", PASSWORD, "routine")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"))
                .andExpect(jsonPath("$.message").value("이미 사용 중인 닉네임입니다."));

        assertThat(userRepository.count()).isEqualTo(1);
    }

    // ───────────── 로그인 ─────────────

    @Test
    @DisplayName("정상: 로그인하면 토큰(120분)을 받고, 그 토큰으로 내 정보를 조회할 수 있음")
    void loginAndMe() throws Exception {
        signup("tae@example.com", PASSWORD, "태형").andExpect(status().isCreated());

        String body = login("  TAE@example.com ", PASSWORD) // 앞뒤 공백·대문자도 같은 이메일로 처리
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(7200))
                .andExpect(jsonPath("$.user.nickname").value("태형"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String token = JsonPath.read(body, "$.accessToken");

        mockMvc.perform(get("/api/auth/me").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("tae@example.com"))
                .andExpect(jsonPath("$.nickname").value("태형"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    @DisplayName("인증 실패: 비밀번호가 틀린 경우와 없는 이메일은 똑같은 401 INVALID_CREDENTIALS (어느 쪽이 틀렸는지 알려 주지 않음)")
    void loginFailuresLookTheSame() throws Exception {
        signup("tae@example.com", PASSWORD, "태형").andExpect(status().isCreated());

        String wrongPassword = login("tae@example.com", "wrong1234")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String unknownEmail = login("nobody@example.com", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(unknownEmail).isEqualTo(wrongPassword);
    }

    @Test
    @DisplayName("입력 오류: 로그인할 때 비밀번호를 비우면 400 VALIDATION_FAILED")
    void loginMissingPassword() throws Exception {
        login("tae@example.com", "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value("비밀번호를 입력해 주세요."));
    }

    @Test
    @DisplayName("입력 오류: 72바이트가 넘는 비밀번호(한글 30자 = 90바이트)로 로그인 → 가입된 이메일·없는 이메일 모두 401 INVALID_CREDENTIALS (서버 오류 500이 아님)")
    void loginWithPasswordOver72Bytes() throws Exception {
        signup("tae@example.com", PASSWORD, "태형").andExpect(status().isCreated());
        String longPassword = "가".repeat(30);

        login("tae@example.com", longPassword)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        login("nobody@example.com", longPassword)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("인증 위반: 정확히 72바이트인 비밀번호로 가입 → 그 비밀번호 뒤에 글자를 더 붙여 로그인 → 401 (BCrypt는 앞 72바이트만 비교하므로 서버가 따로 막음)")
    void loginRejectsCharactersAfter72Bytes() throws Exception {
        String password72Bytes = "가".repeat(23) + "a1b"; // 69바이트 + 3바이트 = 72바이트 (가입 가능한 최대 길이)
        signup("tae@example.com", password72Bytes, "태형").andExpect(status().isCreated());
        login("tae@example.com", password72Bytes).andExpect(status().isOk());

        login("tae@example.com", password72Bytes + "아무거나")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    // ───────────── 토큰 검사 ─────────────

    @Test
    @DisplayName("인증 위반: 토큰 없이 내 정보를 요청하면 401 TOKEN_REQUIRED (WWW-Authenticate: Bearer 헤더 포함)")
    void meWithoutToken() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.code").value("TOKEN_REQUIRED"))
                .andExpect(jsonPath("$.message").value("로그인이 필요합니다."));
    }

    @ParameterizedTest(name = "Authorization: {0}")
    @ValueSource(strings = {"Basic dGFlOnB3", "Bearer", "Bearer not-a-jwt", "Bearer abc.def.ghi"})
    @DisplayName("인증 위반: Bearer 형식이 아니거나 엉터리 토큰이면 401 INVALID_TOKEN")
    void meWithMalformedToken(String header) throws Exception {
        mockMvc.perform(get("/api/auth/me").header(AUTHORIZATION, header))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    @DisplayName("인증 위반: 내 토큰 속 사용자 번호를 다른 사람 번호로 바꾸면 서명이 맞지 않아 401 INVALID_TOKEN")
    void tamperedSubjectIsRejected() throws Exception {
        String myToken = signupAndLogin("me@example.com", "본인");
        signup("other@example.com", PASSWORD, "다른사람").andExpect(status().isCreated());
        long otherId = userRepository.findByEmail("other@example.com").orElseThrow().getId();

        String forged = replaceSubject(myToken, otherId);
        assertThat(forged).isNotEqualTo(myToken);

        mockMvc.perform(get("/api/auth/me").header(AUTHORIZATION, bearer(forged)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    @DisplayName("인증 위반: 로그인 후 119분까지는 통과, 120분이 지나면 401 TOKEN_EXPIRED")
    void expiredToken() throws Exception {
        String token = signupAndLogin("tae@example.com", "태형");

        clock.advance(Duration.ofMinutes(119));
        mockMvc.perform(get("/api/auth/me").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        clock.advance(Duration.ofMinutes(1).plusSeconds(1));
        mockMvc.perform(get("/api/auth/me").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"))
                .andExpect(jsonPath("$.message").value("로그인이 만료되었습니다. 다시 로그인해 주세요."));
    }

    @Test
    @DisplayName("인증 위반: 서명이 맞는 토큰이라도 계정이 DB에 없으면 401 (토큰만 믿지 않고 DB를 확인)")
    void tokenOfMissingUser() throws Exception {
        String token = signupAndLogin("tae@example.com", "태형");
        userRepository.deleteAll();

        mockMvc.perform(get("/api/auth/me").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"))
                .andExpect(jsonPath("$.message").value("계정을 찾을 수 없습니다. 다시 로그인해 주세요."));
    }

    /** 토큰의 내용(가운데 부분)에서 sub만 바꾸고 서명은 그대로 둔다 = 위조 시도 */
    private static String replaceSubject(String token, long newUserId) {
        String[] parts = token.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        String forgedPayload = payload.replaceFirst("\"sub\":\"\\d+\"", "\"sub\":\"" + newUserId + "\"");
        assertThat(forgedPayload).isNotEqualTo(payload);
        return parts[0] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(forgedPayload.getBytes(StandardCharsets.UTF_8))
                + "." + parts[2];
    }
}
