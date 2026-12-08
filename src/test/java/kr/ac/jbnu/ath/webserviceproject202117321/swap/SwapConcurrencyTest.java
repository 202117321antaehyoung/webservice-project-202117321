package kr.ac.jbnu.ath.webserviceproject202117321.swap;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.ConcurrentRequests.runAtOnce;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.ConcurrentRequests.statuses;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.simple;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 중복 요청: 교환 신청·답이 "동시에" 들어오는 상황 (연속 클릭, 두 사람이 서로에게 동시에 신청, 수락과 다른 시작이 겹침).
 * 두 사람의 사용자 행 잠금(번호 순) → 교환 행 잠금과 active_key 유니크 제약이
 * 교환을 하나로, 도전을 0건 또는 2건으로(1건만 남지 않게), 동시 도전을 10개 이하로 지키는지 확인한다.
 */
@DisplayName("중복 요청: 교환 동시 요청")
class SwapConcurrencyTest extends SwapTestSupport {

    /** 경쟁 상황을 확실히 만들려고 "개수를 센 뒤 저장하기 전" 단계를 잠깐 늦출 때 쓴다 */
    @MockitoSpyBean
    private RoutineItemRepository routineItemRepository;

    private String tae;
    private String mina;
    private long taeId;
    private long minaId;
    private long taeRoutine;
    private long minaRoutine;

    @BeforeEach
    void friendsWithRoutines() throws Exception {
        tae = signupAndLogin("tae@example.com", "태형");
        mina = signupAndLogin("mina@example.com", "민아");
        taeId = idOf("tae@example.com");
        minaId = idOf("mina@example.com");
        makeFriends(tae, mina, "민아");
        taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        minaRoutine = createRoutine(mina, simple("민아 7일", 7));
    }

    @Test
    @DisplayName("같은 교환 신청을 동시에 5번 → 201은 1건, 나머지 4건은 409, 교환 1건")
    void sameRequestConcurrently() throws Exception {
        List<Callable<MockHttpServletResponse>> requests = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            requests.add(() -> swapRequest(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1))
                    .andReturn().getResponse());
        }
        List<MockHttpServletResponse> responses = runAtOnce(requests);

        assertThat(statuses(responses)).filteredOn(s -> s == 201).hasSize(1);
        assertThat(statuses(responses)).filteredOn(s -> s == 409).hasSize(4);
        assertThat(count("swaps")).isEqualTo(1);
    }

    @Test
    @DisplayName("두 사람이 서로에게 동시에 교환 신청 (3번 반복) → 매번 201 1건 + 409 1건('먼저 보냈다' 안내), 진행 중 교환 1건")
    void crossRequestsConcurrently() throws Exception {
        for (int round = 0; round < 3; round++) {
            List<MockHttpServletResponse> responses = runAtOnce(List.of(
                    () -> swapRequest(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1))
                            .andReturn().getResponse(),
                    () -> swapRequest(mina, taeId, minaRoutine, taeRoutine, 3, today().plusDays(1))
                            .andReturn().getResponse()));

            assertThat(statuses(responses)).containsExactlyInAnyOrder(201, 409);
            assertThat(activeSwaps()).isEqualTo(1);

            // 다음 반복을 위해 신청한 사람이 취소 → 다시 둘 다 신청할 수 있는 상태
            long id = jdbcTemplate.queryForObject("SELECT id FROM swaps WHERE active_key IS NOT NULL", Long.class);
            String requester = responses.get(0).getStatus() == 201 ? tae : mina;
            swapAction(requester, id, "cancel").andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("받은 사람이 수락을 동시에 2번 (연속 클릭) → 200 1건 + 409 1건, 교환 도전은 정확히 2건")
    void doubleAccept() throws Exception {
        long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));

        List<MockHttpServletResponse> responses = runAtOnce(List.of(
                () -> swapAction(mina, swapId, "accept").andReturn().getResponse(),
                () -> swapAction(mina, swapId, "accept").andReturn().getResponse()));

        assertThat(statuses(responses)).containsExactlyInAnyOrder(200, 409);
        assertThat(count("trials")).isEqualTo(2);
        assertThat(count("trial_days")).isEqualTo(6);
    }

    @Test
    @DisplayName("받은 사람의 수락과 거절이 동시에 (3번 반복) → 하나만 200, 결과에 맞게 도전 2건 또는 0건 (1건만 남는 일 없음)")
    void acceptAndRejectConcurrently() throws Exception {
        for (int round = 0; round < 3; round++) {
            long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));

            List<MockHttpServletResponse> responses = runAtOnce(List.of(
                    () -> swapAction(mina, swapId, "accept").andReturn().getResponse(),
                    () -> swapAction(mina, swapId, "reject").andReturn().getResponse()));

            assertThat(statuses(responses)).containsExactlyInAnyOrder(200, 409);
            boolean accepted = responses.get(0).getStatus() == 200;
            int trials = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM trials WHERE swap_id = ?", Integer.class,
                    swapId);
            assertThat(swapStatusInDb(swapId)).isEqualTo(accepted ? "ACCEPTED" : "REJECTED");
            assertThat(trials).isEqualTo(accepted ? 2 : 0);

            if (accepted) {
                swapAction(tae, swapId, "cancel").andExpect(status().isOk()); // 시작 전 확정 취소 → 다음 반복
            }
        }
    }

    @Test
    @DisplayName("동시 도전 9개인 민아가 교환 수락과 따라 하기 시작을 동시에 (3번 반복, 센 뒤 저장 전에 0.3초 멈춤) → 매번 한쪽만 성공, 진행 중 도전은 10개를 넘지 않음")
    void acceptAndFollowAtNineSlots() throws Exception {
        String junho = signupAndLogin("junho@example.com", "준호");
        List<Long> junhoRoutines = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            junhoRoutines.add(createRoutine(junho, simple("준호 루틴 " + i, 3)));
        }
        for (int i = 0; i < 9; i++) {
            startTrial(mina, junhoRoutines.get(i), today()); // 민아는 9개 진행 중
        }
        long tenth = junhoRoutines.get(9);
        long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));

        // 두 요청 모두 "동시 도전 수를 센 뒤, 도전을 저장하기 전"에 할 일 있는 일차를 읽는다(findWorkDayNos).
        // 여기서 0.3초 멈추게 하면 잠금이 없을 때 두 요청이 모두 9개로 세고 저장해 11개가 된다 → 사용자 행 잠금만이 막을 수 있다
        doAnswer(invocation -> {
            Thread.sleep(300);
            return invocation.callRealMethod();
        }).when(routineItemRepository).findWorkDayNos(anyLong(), anyInt());

        for (int round = 0; round < 3; round++) {
            long currentSwap = swapId;
            List<MockHttpServletResponse> responses = runAtOnce(List.of(
                    () -> swapAction(mina, currentSwap, "accept").andReturn().getResponse(),
                    () -> startTrialRequest(mina, tenth, today()).andReturn().getResponse()));

            assertThat(statuses(responses)).filteredOn(s -> s == 409).hasSize(1);
            assertThat(activeTrialsOf(minaId)).isEqualTo(10);

            // 다음 반복: 성공한 쪽을 되돌려 다시 9개로
            if (responses.get(0).getStatus() == 200) {
                swapAction(mina, currentSwap, "cancel").andExpect(status().isOk());
                swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));
            } else {
                long followed = jdbcTemplate.queryForObject(
                        "SELECT id FROM trials WHERE user_id = ? AND routine_id = ? AND status = 'ACTIVE'", Long.class,
                        minaId, tenth);
                quitTrial(mina, followed).andExpect(status().isOk());
            }
            assertThat(activeTrialsOf(minaId)).isEqualTo(9);
        }
    }

    private int activeSwaps() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM swaps WHERE active_key IS NOT NULL", Integer.class);
    }

    private int activeTrialsOf(long userId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM trials WHERE user_id = ? AND status = 'ACTIVE'",
                Integer.class, userId);
    }
}
