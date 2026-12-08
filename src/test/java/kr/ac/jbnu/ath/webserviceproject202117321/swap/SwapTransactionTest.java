package kr.ac.jbnu.ath.webserviceproject202117321.swap;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.simple;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.atomic.AtomicInteger;

import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsService;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 처리 도중 오류: 교환 수락(교환 + 도전 2건 + 일차 기록 + 체크리스트)과 확정 취소(교환 + 도전 2건)를
 * 일부만 저장된 상태로 남기지 않는지 확인한다. 실제 저장을 한 "직후"에 일부러 예외를 던진다.
 */
@DisplayName("처리 도중 오류: 교환 트랜잭션")
class SwapTransactionTest extends SwapTestSupport {

    @MockitoSpyBean
    private TrialItemRepository trialItemRepository;

    @MockitoSpyBean
    private StatsService statsService;

    private String tae;
    private String mina;
    private long swapId;

    @BeforeEach
    void requested() throws Exception {
        tae = signupAndLogin("tae@example.com", "태형");
        mina = signupAndLogin("mina@example.com", "민아");
        makeFriends(tae, mina, "민아");
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        swapId = requestSwap(tae, idOf("mina@example.com"), taeRoutine, minaRoutine, 3, today().plusDays(1));
    }

    @Test
    @DisplayName("수락 중 두 번째 도전의 체크리스트 복사를 마친 직후 실패 → 500, 교환 REQUESTED·도전·일차 기록·체크리스트 모두 0건 → 다시 수락하면 정상")
    void acceptRollsBackAfterSecondSnapshot() throws Exception {
        AtomicInteger copies = new AtomicInteger();
        doAnswer(invocation -> {
            Object copied = invocation.callRealMethod(); // 체크리스트를 실제로 저장한 다음
            if (copies.incrementAndGet() == 2) {         // 두 번째 도전에서만 실패
                throw new IllegalStateException("테스트: 두 번째 스냅샷 직후 실패");
            }
            return copied;
        }).when(trialItemRepository).copyFromRoutine(anyLong(), anyLong(), anyInt());

        swapAction(mina, swapId, "accept")
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));

        assertThat(swapStatusInDb(swapId)).isEqualTo("REQUESTED");
        assertThat(count("trials")).isZero();
        assertThat(count("trial_days")).isZero();
        assertThat(count("trial_items")).isZero();

        swapAction(mina, swapId, "accept").andExpect(status().isOk()); // 세 번째·네 번째 복사는 정상
        assertThat(count("trials")).isEqualTo(2);
        assertThat(count("trial_items")).isEqualTo(6);
    }

    @Test
    @DisplayName("확정 취소 중 도전 2건의 취소를 DB에 반영한 직후 실패 → 500, 교환 ACCEPTED·도전 2건 ACTIVE 그대로 → 다시 취소하면 정상")
    void cancelRollsBackAfterTrialsCanceled() throws Exception {
        swapAction(mina, swapId, "accept").andExpect(status().isOk());
        // 취소는 도전 2건을 CANCELED로 DB에 반영(flush)한 뒤 응답을 만든다 → 응답을 만들 때 실패시킴
        doThrow(new IllegalStateException("테스트: 도전 취소 직후 실패")).when(statsService).titles(any());

        swapAction(tae, swapId, "cancel")
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));

        assertThat(swapStatusInDb(swapId)).isEqualTo("ACCEPTED");
        assertThat(jdbcTemplate.queryForList("SELECT status FROM trials", String.class))
                .containsExactly("ACTIVE", "ACTIVE");

        doCallRealMethod().when(statsService).titles(any());
        swapAction(tae, swapId, "cancel").andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForList("SELECT status FROM trials", String.class))
                .containsExactly("CANCELED", "CANCELED");
    }
}
