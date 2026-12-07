package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.AdminAccountService.Result;
import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import kr.ac.jbnu.ath.webserviceproject202117321.user.Role;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 관리자 계정 준비(서버 설정 ADMIN_*) 테스트.
 * 앱 시작 때 부르는 AdminAccountService.prepare()를 설정값을 바꿔 가며 직접 호출한다.
 * 앱 시작과 실제로 연결되는지는 AdminAccountStartupTest가 확인한다.
 */
@DisplayName("관리자 계정 준비 (서버 설정 ADMIN_*)")
class AdminAccountTest extends ApiTestSupport {

    private static final String ADMIN_EMAIL = "admin@example.com";
    private static final String ADMIN_PASSWORD = "admin12345";

    @Autowired
    private AdminAccountService adminAccountService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("정상: 설정 없음(ADMIN_EMAIL 비어 있음) → 준비 실행 → 아무 계정도 만들지 않음")
    void notConfigured() {
        assertThat(adminAccountService.prepare(settings("", "", ""))).isEqualTo(Result.NOT_CONFIGURED);
        assertThat(adminAccountService.prepare(settings(null, null, null))).isEqualTo(Result.NOT_CONFIGURED);

        assertThat(userRepository.count()).isZero();
    }

    @Test
    @DisplayName("정상: 관리자 이메일 계정 없음 → 준비 실행 → ADMIN 계정 생성(비밀번호는 BCrypt 해시), 그 계정으로 로그인해 관리자 API 200")
    void createsAdmin() throws Exception {
        Result result = adminAccountService.prepare(settings("Admin@Example.com", ADMIN_PASSWORD, "관리자"));

        assertThat(result).isEqualTo(Result.CREATED);
        User saved = userRepository.findByEmail(ADMIN_EMAIL).orElseThrow(); // 회원가입과 같이 소문자로 저장
        assertThat(saved.getRole()).isEqualTo(Role.ADMIN);
        assertThat(saved.getNickname()).isEqualTo("관리자");
        assertThat(saved.getPasswordHash()).startsWith("$2").isNotEqualTo(ADMIN_PASSWORD);
        assertThat(passwordEncoder.matches(ADMIN_PASSWORD, saved.getPasswordHash())).isTrue();

        String token = loginToken(ADMIN_EMAIL, ADMIN_PASSWORD);
        mockMvc.perform(get("/api/auth/me").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
        mockMvc.perform(get("/api/test-probe/admin").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("중복 요청: 관리자 계정이 이미 있음(앱 재시작) → 같은 설정·바뀐 비밀번호·지운 비밀번호로 다시 실행 → 계정 1개, 저장된 비밀번호 그대로")
    void restartKeepsSingleAdmin() {
        adminAccountService.prepare(settings(ADMIN_EMAIL, ADMIN_PASSWORD, "관리자"));
        String hashBefore = userRepository.findByEmail(ADMIN_EMAIL).orElseThrow().getPasswordHash();

        Result sameSettings = adminAccountService.prepare(settings(ADMIN_EMAIL, ADMIN_PASSWORD, "관리자"));
        Result changedPassword = adminAccountService.prepare(settings(ADMIN_EMAIL, "changed12345", "관리자"));
        Result passwordRemoved = adminAccountService.prepare(settings(ADMIN_EMAIL, "", "")); // 만든 뒤 ADMIN_PASSWORD를 지운 경우

        assertThat(List.of(sameSettings, changedPassword, passwordRemoved)).containsOnly(Result.ALREADY_ADMIN);
        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(userRepository.findByEmail(ADMIN_EMAIL).orElseThrow().getPasswordHash()).isEqualTo(hashBefore);
    }

    @Test
    @DisplayName("정상: 일반 회원으로 가입한 이메일 + 그 계정의 비밀번호 → 준비 실행 → ADMIN으로 바뀌고, 전에 받은 토큰으로도 바로 관리자 API 200")
    void promotesExistingUserWhenPasswordMatches() throws Exception {
        String token = signupAndLogin(ADMIN_EMAIL, "운영자"); // 비밀번호 PASSWORD로 가입한 일반 회원
        mockMvc.perform(get("/api/test-probe/admin").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isForbidden());

        Result result = adminAccountService.prepare(settings(ADMIN_EMAIL, PASSWORD, "다른닉네임"));

        assertThat(result).isEqualTo(Result.PROMOTED);
        // 역할은 토큰이 아니라 요청마다 DB에서 읽기 때문에, 다시 로그인하지 않아도 바로 반영된다 (M1 결정)
        mockMvc.perform(get("/api/test-probe/admin").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        User user = userRepository.findByEmail(ADMIN_EMAIL).orElseThrow();
        assertThat(user.getNickname()).isEqualTo("운영자"); // 기존 계정의 닉네임·비밀번호는 건드리지 않음
        assertThat(userRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("권한 위반: 다른 사람이 관리자 이메일로 먼저 일반 가입 → 그 계정 비밀번호를 모른 채 준비 실행 → 시작 거부, 그 계정은 USER 그대로")
    void refusesPromotionWithoutAccountPassword() throws Exception {
        signup(ADMIN_EMAIL, PASSWORD, "선점한사람").andExpect(status().isCreated());

        assertThatThrownBy(() -> adminAccountService.prepare(settings(ADMIN_EMAIL, ADMIN_PASSWORD, "관리자")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("이미 일반 회원으로 가입된 계정");

        assertThat(userRepository.findByEmail(ADMIN_EMAIL).orElseThrow().getRole()).isEqualTo(Role.USER);
        assertThat(userRepository.count()).isEqualTo(1);
    }

    @ParameterizedTest(name = "{3} ← email={0}, password={1}, nickname={2}")
    @MethodSource("invalidSettings")
    @DisplayName("입력 오류: 관리자 설정이 회원가입 규칙에 맞지 않음 → 준비 실행 → 시작 거부(어느 설정이 왜 틀렸는지 안내), 계정 0개")
    void refusesInvalidSettings(String email, String password, String nickname, String expectedMessage) {
        assertThatThrownBy(() -> adminAccountService.prepare(settings(email, password, nickname)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(expectedMessage);

        assertThat(userRepository.count()).isZero();
    }

    static Stream<Arguments> invalidSettings() {
        return Stream.of(
                arguments("admin", ADMIN_PASSWORD, "관리자", "ADMIN_EMAIL: 이메일 형식"),
                arguments(ADMIN_EMAIL, "", "관리자", "ADMIN_PASSWORD: 비밀번호를 입력"),
                arguments(ADMIN_EMAIL, "short1", "관리자", "ADMIN_PASSWORD: 비밀번호는 8~64자"),
                arguments(ADMIN_EMAIL, "onlyletters", "관리자", "ADMIN_PASSWORD: 비밀번호에는 영문과 숫자"),
                arguments(ADMIN_EMAIL, "가".repeat(24) + "a1", "관리자", "72바이트"),
                arguments(ADMIN_EMAIL, ADMIN_PASSWORD, "", "ADMIN_NICKNAME: 닉네임을 입력"),
                arguments(ADMIN_EMAIL, ADMIN_PASSWORD, "관 리 자", "ADMIN_NICKNAME: 닉네임은 2~12자")
        );
    }

    @Test
    @DisplayName("중복 요청: 관리자 닉네임을 다른 회원이 이미 사용 → 준비 실행 → 시작 거부, 관리자 계정은 생기지 않고 기존 회원 1명 그대로")
    void refusesDuplicateNickname() throws Exception {
        signup("someone@example.com", PASSWORD, "관리자").andExpect(status().isCreated());

        assertThatThrownBy(() -> adminAccountService.prepare(settings(ADMIN_EMAIL, ADMIN_PASSWORD, "관리자")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("이미 사용 중인 닉네임");

        assertThat(userRepository.findByEmail(ADMIN_EMAIL)).isEmpty();
        assertThat(userRepository.count()).isEqualTo(1);
    }

    private static AdminAccountProperties settings(String email, String password, String nickname) {
        return new AdminAccountProperties(email, password, nickname);
    }

    private String loginToken(String email, String password) throws Exception {
        String body = login(email, password).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.accessToken");
    }
}
