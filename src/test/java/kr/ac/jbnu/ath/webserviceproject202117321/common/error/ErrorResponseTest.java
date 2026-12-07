package kr.ac.jbnu.ath.webserviceproject202117321.common.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;

/** 공통 에러 응답 테스트: 어떤 실패든 {code, message} 형식으로 이유를 알려 주는지 */
@DisplayName("공통 에러 응답")
class ErrorResponseTest extends ApiTestSupport {

    @Test
    @DisplayName("입력 오류: JSON이 깨져 있으면 400 BAD_INPUT")
    void brokenJson() throws Exception {
        mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("{\"email\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_INPUT"))
                .andExpect(jsonPath("$.message").value("요청 형식이 올바르지 않습니다."));
    }

    @Test
    @DisplayName("없는 API 주소는 로그인 여부와 상관없이 404 NOT_FOUND")
    void unknownApiPath() throws Exception {
        mockMvc.perform(get("/api/nothing-here"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("지원하지 않는 방식(GET으로 로그인)은 405 METHOD_NOT_ALLOWED")
    void wrongMethod() throws Exception {
        mockMvc.perform(get("/api/auth/login"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("JSON이 아닌 형식으로 보내면 415 UNSUPPORTED_MEDIA_TYPE")
    void wrongContentType() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.TEXT_PLAIN).content("email=a"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    @DisplayName("최종 방어선: 서비스 검사를 건너뛰고 같은 이메일을 직접 저장해도 DB 유니크 제약이 막고, 안내 문구가 정해짐")
    void uniqueConstraintIsTheLastDefense() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 7, 9, 0);
        userRepository.saveAndFlush(User.signUp("same@example.com", "hash", "첫번째", now));

        DataIntegrityViolationException e = catchThrowableOfType(DataIntegrityViolationException.class,
                () -> userRepository.saveAndFlush(User.signUp("same@example.com", "hash", "두번째", now)));

        assertThat(e).isNotNull();
        assertThat(ConstraintMessages.find(e)).contains("이미 가입된 이메일입니다.");
        assertThat(ConstraintMessages.isUniqueViolation(e)).isTrue();
        assertThat(userRepository.count()).isEqualTo(1);
    }
}
