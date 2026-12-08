package kr.ac.jbnu.ath.webserviceproject202117321.trial;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.simple;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import com.jayway.jsonpath.JsonPath;
import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 처리 도중 오류: 여러 데이터를 함께 저장하는 중간에 일부러 실패를 일으켜도 "일부만 저장"되지 않는지 확인한다.
 * 저장소를 감시(spy)해서, 실제 저장을 한 "직후"에 예외를 던지게 바꾼다 → 이미 DB에 들어간 행까지 되돌려지는지 본다.
 */
@DisplayName("처리 도중 오류: 따라 하기 트랜잭션")
class TrialTransactionTest extends ApiTestSupport {

    @MockitoSpyBean
    private TrialItemRepository trialItemRepository;

    @MockitoSpyBean
    private TrialDayRepository trialDayRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("시작 중 체크리스트 복사(스냅샷)를 마친 직후 실패 → 500, 먼저 저장된 도전·일차 기록·체크리스트까지 모두 되돌려져 0건")
    void startRollsBackAfterSnapshot() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        String mina = signupAndLogin("mina@example.com", "민아");
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        doAnswer(invocation -> {
            invocation.callRealMethod(); // 체크리스트 3줄을 실제로 저장한 다음
            throw new IllegalStateException("테스트: 스냅샷 직후 실패");
        }).when(trialItemRepository).copyFromRoutine(anyLong(), anyLong(), anyInt());

        startTrialRequest(mina, routineId, today())
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));

        assertThat(count("trials")).isZero();
        assertThat(count("trial_days")).isZero();
        assertThat(count("trial_items")).isZero();
    }

    @Test
    @DisplayName("일차 완료 중 일차 기록 저장 직후 실패 → 500, 일차 기록은 완료 전·완료 일차 수 0 그대로 → 다시 누르면 정상 완료")
    void completeRollsBackAfterDayRecord() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        String mina = signupAndLogin("mina@example.com", "민아");
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        long trialId = startTrial(mina, routineId, today());
        String detail = body(mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(mina))));
        long itemId = ((Number) JsonPath.read(detail, "$.days[0].items[0].id")).longValue();
        mockMvc.perform(patch("/api/trials/{id}/items/{itemId}", trialId, itemId)
                        .header(AUTHORIZATION, bearer(mina))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("checked", true)))
                .andExpect(status().isOk());

        doAnswer(invocation -> {
            invocation.callRealMethod(); // 일차 기록을 실제로 완료(done = TRUE)로 바꾼 다음
            throw new IllegalStateException("테스트: 일차 기록 저장 직후 실패");
        }).when(trialDayRepository).markDone(anyLong(), anyInt(), any(LocalDateTime.class));

        mockMvc.perform(post("/api/trials/{id}/days/1/complete", trialId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(status().isInternalServerError());

        assertThat(doneDayRecords(trialId)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT done_days FROM trials WHERE id = ?", Integer.class, trialId))
                .isZero();

        // 오류가 사라지면 같은 일차를 다시 완료할 수 있다 (되돌려졌으므로 "이미 완료"가 아님)
        doCallRealMethod().when(trialDayRepository).markDone(anyLong(), anyInt(), any(LocalDateTime.class));
        mockMvc.perform(post("/api/trials/{id}/days/1/complete", trialId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.doneDays").value(1));
        assertThat(doneDayRecords(trialId)).isEqualTo(1);
    }

    private int doneDayRecords(long trialId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM trial_days WHERE trial_id = ? AND done = TRUE", Integer.class, trialId);
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
