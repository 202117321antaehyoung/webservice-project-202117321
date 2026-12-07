package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import kr.ac.jbnu.ath.webserviceproject202117321.user.Role;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 인터셉터 규칙 테스트: 공개 API / 로그인 필요 API / 관리자 API.
 * 테스트 전용 API(/api/test-probe/**, ProbeController)로 검사한다.
 */
@DisplayName("인터셉터: 인증 → 권한 순서 검사")
class AuthInterceptorTest extends ApiTestSupport {

    @Test
    @DisplayName("공개 API: 토큰이 없어도 200, 비로그인으로 처리")
    void publicApiWithoutToken() throws Exception {
        mockMvc.perform(get("/api/test-probe/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loggedIn").value(false));
    }

    @Test
    @DisplayName("공개 API: 유효한 토큰이 있으면 로그인 사용자로 처리")
    void publicApiWithToken() throws Exception {
        String token = signupAndLogin("tae@example.com", "태형");

        mockMvc.perform(get("/api/test-probe/public").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loggedIn").value(true));
    }

    @Test
    @DisplayName("공개 API: 만료되거나 엉터리인 토큰은 오류 대신 비로그인으로 처리 (인기 페이지 등은 항상 보여야 함)")
    void publicApiWithBadToken() throws Exception {
        String token = signupAndLogin("tae@example.com", "태형");
        clock.advance(Duration.ofHours(3));

        mockMvc.perform(get("/api/test-probe/public").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loggedIn").value(false));
        mockMvc.perform(get("/api/test-probe/public").header(AUTHORIZATION, "Bearer abc.def.ghi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loggedIn").value(false));
    }

    @Test
    @DisplayName("인증 위반: @PublicApi가 없는 API는 토큰 없이 401 TOKEN_REQUIRED (기본값이 막힘)")
    void memberApiWithoutToken() throws Exception {
        mockMvc.perform(get("/api/test-probe/member"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REQUIRED"));
    }

    @Test
    @DisplayName("권한 위반: 일반 사용자가 관리자 API를 호출하면 403 FORBIDDEN")
    void adminApiByUser() throws Exception {
        String token = signupAndLogin("user@example.com", "일반사용자");

        mockMvc.perform(get("/api/test-probe/admin").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("관리자만 사용할 수 있는 기능입니다."));
    }

    @Test
    @DisplayName("정상: 관리자는 관리자 API를 호출할 수 있음")
    void adminApiByAdmin() throws Exception {
        String token = signupAndLogin("admin@example.com", "관리자");
        changeRole("admin@example.com", Role.ADMIN);

        mockMvc.perform(get("/api/test-probe/admin").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admin").value(true));
    }

    @Test
    @DisplayName("권한 위반: 관리자일 때 받은 토큰이라도 관리자에서 해제되면 바로 403 (역할은 토큰이 아니라 DB에서 확인)")
    void demotedAdminIsBlockedImmediately() throws Exception {
        String token = signupAndLogin("admin@example.com", "관리자");
        changeRole("admin@example.com", Role.ADMIN);
        mockMvc.perform(get("/api/test-probe/admin").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        changeRole("admin@example.com", Role.USER);

        mockMvc.perform(get("/api/test-probe/admin").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("검사 순서: 관리자 API도 토큰이 없으면 권한(403)보다 인증(401)을 먼저 알려 줌")
    void authenticationBeforeAuthorization() throws Exception {
        mockMvc.perform(get("/api/test-probe/admin"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REQUIRED"));
    }

    private void changeRole(String email, Role role) {
        User user = userRepository.findByEmail(email).orElseThrow();
        user.changeRole(role);
        userRepository.save(user);
    }
}
