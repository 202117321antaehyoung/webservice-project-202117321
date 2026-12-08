package kr.ac.jbnu.ath.webserviceproject202117321.review;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.simple;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 처리 도중 오류: 후기 저장과 하트 수 +1 중간에 일부러 실패를 일으켜도 "일부만 저장"되지 않는지 확인한다.
 * 저장소를 감시(spy)해서, 하트 수를 실제로 올린 "직후"에 예외를 던지게 바꾼다.
 */
@DisplayName("처리 도중 오류: 후기·하트 트랜잭션")
class ReviewTransactionTest extends ApiTestSupport {

    @MockitoSpyBean
    private ReviewRepository reviewRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("후기 저장 → 하트 수 +1을 마친 직후 실패 → 500, 후기 0건·하트 수 0 (하트 수와 하트 후기 수가 어긋나지 않음) → 다시 보내면 201")
    void heartRollsBackWithReview() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        String mina = signupAndLogin("mina@example.com", "민아");
        long routineId = createRoutine(tae, simple("1일 루틴", 1));
        long trialId = startTrial(mina, routineId, today());
        passDay(mina, trialId, 1);
        doAnswer(invocation -> {
            invocation.callRealMethod(); // 하트 수를 실제로 +1 한 다음
            throw new IllegalStateException("테스트: 하트 수 증가 직후 실패");
        }).when(reviewRepository).addHeart(anyLong());

        reviewRequest(mina, trialId, true, "좋아요")
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM reviews", Integer.class)).isZero();
        assertThat(heartCount(routineId)).isZero();

        // 오류가 사라지면 같은 요청이 정상 처리된다 (되돌려졌으므로 "이미 후기 있음"이 아님)
        doCallRealMethod().when(reviewRepository).addHeart(anyLong());
        reviewRequest(mina, trialId, true, "좋아요").andExpect(status().isCreated());
        assertThat(heartCount(routineId)).isEqualTo(1);
        assertThat(reviewRepository.countHearted(routineId)).isEqualTo(1);
    }

    private int heartCount(long routineId) {
        return jdbcTemplate.queryForObject("SELECT heart_count FROM routines WHERE id = ?", Integer.class, routineId);
    }
}
