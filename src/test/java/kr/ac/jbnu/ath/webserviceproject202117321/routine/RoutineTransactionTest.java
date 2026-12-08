package kr.ac.jbnu.ath.webserviceproject202117321.routine;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.simple;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 처리 도중 오류: 루틴 저장 중간에 일부러 실패를 일으켜도 "일부만 저장"되지 않는지 확인한다.
 * RoutineItemRepository를 감시(spy)해서, 원하는 순간에만 예외를 던지게 바꾼다.
 */
@DisplayName("처리 도중 오류: 루틴 저장 트랜잭션")
class RoutineTransactionTest extends ApiTestSupport {

    @MockitoSpyBean
    private RoutineItemRepository routineItemRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("등록 중 할 일 저장이 실패 → 500, 먼저 저장된 루틴 행도 되돌려져 루틴 0건·할 일 0건")
    void createRollsBackWhenItemsFail() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        doThrow(new IllegalStateException("테스트: 할 일 저장 실패"))
                .when(routineItemRepository).insertAll(anyLong(), anyList());

        mockMvc.perform(post("/api/routines")
                        .header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(simple("저장 실패할 루틴", 3))))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));

        assertThat(count("routines")).isZero();
        assertThat(count("routine_items")).isZero();
    }

    @Test
    @DisplayName("수정 중 새 할 일 저장이 실패 → 500, 옛 할 일 삭제와 제목 변경까지 되돌려져 수정 전 그대로")
    void updateRollsBackWhenItemsFail() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        long id = createRoutine(tae, simple("처음 제목", 3));

        Mockito.clearInvocations(routineItemRepository);
        doThrow(new IllegalStateException("테스트: 할 일 저장 실패"))
                .when(routineItemRepository).insertAll(anyLong(), anyList());

        mockMvc.perform(put("/api/routines/{id}", id)
                        .header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(simple("바꾸려던 제목", 5))))
                .andExpect(status().isInternalServerError());

        mockMvc.perform(get("/api/routines/{id}", id))
                .andExpect(jsonPath("$.title").value("처음 제목"))
                .andExpect(jsonPath("$.durationDays").value(3));
        assertThat(count("routine_items")).isEqualTo(3);
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
