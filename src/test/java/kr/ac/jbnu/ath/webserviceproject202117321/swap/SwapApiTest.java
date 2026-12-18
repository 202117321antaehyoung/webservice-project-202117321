package kr.ac.jbnu.ath.webserviceproject202117321.swap;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.simple;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.weekRoutine;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.with;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * 친구 교환 API (design.md 5-2, 6장 "교환"): 정상 흐름 / 권한 위반 / 입력·상태 오류.
 * 기본 시각은 2026-12-07 09:00. 교환 시작일은 내일(12-08)부터 고를 수 있다.
 * 태형과 민아는 매 테스트 시작 때 친구가 된다.
 */
@DisplayName("교환 API")
class SwapApiTest extends SwapTestSupport {

    private String tae;
    private String mina;
    private long taeId;
    private long minaId;

    @BeforeEach
    void friends() throws Exception {
        tae = signupAndLogin("tae@example.com", "태형");
        mina = signupAndLogin("mina@example.com", "민아");
        taeId = idOf("tae@example.com");
        minaId = idOf("mina@example.com");
        makeFriends(tae, mina, "민아");
    }

    // ───────────── 정상 처리 ─────────────

    @Test
    @DisplayName("정상: 30일 루틴과 7일 루틴(같은 분야)으로 3일 교환 신청 → 수락 → 각자 상대 루틴의 1~3일차로 체험 도전 2건, 상대 도전은 상태만 보임")
    void requestAndAcceptTaste() throws Exception {
        long taeRoutine = createRoutine(tae, simple("토익 30일", 30));
        long minaRoutine = createRoutine(mina, simple("단어 7일", 7));

        String created = body(swapRequest(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andExpect(jsonPath("$.statusLabel").value("수락 대기"))
                .andExpect(jsonPath("$.direction").value("SENT"))
                .andExpect(jsonPath("$.partner.nickname").value("민아"))
                .andExpect(jsonPath("$.myRoutine.title").value("토익 30일"))
                .andExpect(jsonPath("$.partnerRoutine.title").value("단어 7일"))
                .andExpect(jsonPath("$.myScope").value("TASTE"))
                .andExpect(jsonPath("$.partnerScope").value("TASTE"))
                .andExpect(jsonPath("$.myTrial").doesNotExist()));
        long swapId = ((Number) JsonPath.read(created, "$.id")).longValue();
        assertThat(count("trials")).isZero(); // 신청만으로는 도전이 생기지 않는다

        mySwaps(mina).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].direction").value("RECEIVED"))
                .andExpect(jsonPath("$.items[0].partner.nickname").value("태형"));

        ResultActions accepted = swapAction(mina, swapId, "accept").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.statusLabel").value("시작 전"))
                .andExpect(jsonPath("$.myTrial.status").value("ACTIVE"))
                .andExpect(jsonPath("$.partnerTrial.status").value("ACTIVE"))
                .andExpect(jsonPath("$.partnerTrial.id").doesNotExist());
        long minaTrial = myTrialIdOf(accepted);

        // 민아는 태형의 30일 루틴 중 1~3일차만 (스냅샷)
        mockMvc.perform(get("/api/trials/{id}", minaTrial).header(AUTHORIZATION, bearer(mina)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trial.routineTitle").value("토익 30일"))
                .andExpect(jsonPath("$.trial.mode").value("SWAP"))
                .andExpect(jsonPath("$.trial.scope").value("TASTE"))
                .andExpect(jsonPath("$.trial.swapId").value(swapId))
                .andExpect(jsonPath("$.trial.durationDays").value(3))
                .andExpect(jsonPath("$.days.length()").value(3))
                .andExpect(jsonPath("$.days[2].items[0].content").value("3일차 할 일"));
        // 상대 도전의 체크리스트는 볼 수 없다
        mockMvc.perform(get("/api/trials/{id}", minaTrial).header(AUTHORIZATION, bearer(tae)))
                .andExpect(status().isForbidden());

        assertThat(count("trials")).isEqualTo(2);
        assertThat(count("trial_days")).isEqualTo(6);
        assertThat(count("trial_items")).isEqualTo(6);
        mockMvc.perform(get("/api/me/trials").header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.activeCount").value(1))
                .andExpect(jsonPath("$.items[0].routineTitle").value("단어 7일"))
                .andExpect(jsonPath("$.items[0].swapId").value(swapId));
    }

    @Test
    @DisplayName("정상: 3일 루틴끼리 3일 교환 → 둘 다 루틴 전체(FULL) → 3일 모두 완료해 완주 → 하트 가능, 교환 '끝남' → 다시 신청하면 지난 교환은 ENDED로 저장")
    void fullSwapEndsAndCanSwapAgain() throws Exception {
        long taeRoutine = createRoutine(tae, simple("태형 3일", 3));
        long minaRoutine = createRoutine(mina, simple("민아 3일", 3));
        long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));
        swapAction(mina, swapId, "accept").andExpect(status().isOk())
                .andExpect(jsonPath("$.myScope").value("FULL"))
                .andExpect(jsonPath("$.partnerScope").value("FULL"));
        long taeTrial = trialIdOf(swapId, taeId);
        long minaTrial = trialIdOf(swapId, minaId);

        for (int day = 1; day <= 3; day++) {
            nextDay();
            relogin();
            passDay(tae, taeTrial, day);
            passDay(mina, minaTrial, day);
            if (day == 1) {
                mySwaps(tae).andExpect(jsonPath("$.items[0].statusLabel").value("진행 중"));
            }
        }

        mySwaps(tae).andExpect(jsonPath("$.items[0].status").value("ENDED"))
                .andExpect(jsonPath("$.items[0].statusLabel").value("끝남"))
                .andExpect(jsonPath("$.items[0].myTrial.statusLabel").value("완주"))
                .andExpect(jsonPath("$.items[0].partnerTrial.achievementRate").value(100));
        assertThat(swapStatusInDb(swapId)).isEqualTo("ACCEPTED"); // 종료는 계산해서 보여 주고, 저장은 다음 신청 때
        reviewRequest(mina, minaTrial, true, "교환 덕분에 좋은 루틴을 알았어요").andExpect(status().isCreated())
                .andExpect(jsonPath("$.hearted").value(true));

        long again = requestSwap(tae, minaId, taeRoutine, minaRoutine, 1, today().plusDays(1));
        assertThat(swapStatusInDb(swapId)).isEqualTo("ENDED");
        assertThat(jdbcTemplate.queryForObject("SELECT active_key FROM swaps WHERE id = ?", String.class, swapId))
                .isNull();
        assertThat(swapStatusInDb(again)).isEqualTo("REQUESTED");
    }

    @Test
    @DisplayName("정상: 7일 루틴끼리 3일 체험 → 태형은 2일차에 그만두기(중도 포기), 민아는 계속 → 3일차가 지나면 민아 체험 완료·교환 끝남 → 체험 후기는 하트 없이만")
    void tasteSwapWithQuit() throws Exception {
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));
        swapAction(mina, swapId, "accept").andExpect(status().isOk());
        long taeTrial = trialIdOf(swapId, taeId);
        long minaTrial = trialIdOf(swapId, minaId);

        nextDay();
        relogin();
        passDay(tae, taeTrial, 1);
        passDay(mina, minaTrial, 1);
        nextDay();
        relogin();
        quitTrial(tae, taeTrial).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("QUIT"));
        mySwaps(mina).andExpect(jsonPath("$.items[0].status").value("ACCEPTED")) // 상대 도전은 그대로 이어짐
                .andExpect(jsonPath("$.items[0].partnerTrial.statusLabel").value("중도 포기"));
        passDay(mina, minaTrial, 2);
        nextDay(); // 3일차는 하지 않음
        nextDay(); // 3일차의 날짜가 지남
        relogin();

        mySwaps(mina).andExpect(jsonPath("$.items[0].status").value("ENDED"))
                .andExpect(jsonPath("$.items[0].myTrial.statusLabel").value("체험 완료"))
                .andExpect(jsonPath("$.items[0].myTrial.achievementRate").value(66));
        reviewRequest(mina, minaTrial, true, "체험 좋았어요").andExpect(status().isConflict());
        reviewRequest(mina, minaTrial, false, "체험 좋았어요").andExpect(status().isCreated())
                .andExpect(jsonPath("$.hearted").value(false));
    }

    @Test
    @DisplayName("정상: 받은 사람이 거절 → '거절됨' → 다시 신청 → 신청자가 취소 → '취소됨' → 다시 신청 가능, 도전은 0건")
    void rejectAndCancelRequest() throws Exception {
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        LocalDate start = today().plusDays(1);

        long first = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, start);
        swapAction(mina, first, "reject").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.statusLabel").value("거절됨"));

        long second = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, start);
        swapAction(tae, second, "cancel").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELED"))
                .andExpect(jsonPath("$.statusLabel").value("취소됨"));

        requestSwap(tae, minaId, taeRoutine, minaRoutine, 7, start);
        assertThat(count("swaps")).isEqualTo(3);
        assertThat(count("trials")).isZero();
    }

    @Test
    @DisplayName("정상: 수락한 교환을 시작 전날 받은 사람이 취소 → 교환과 도전 2건 모두 취소, 동시 도전 수가 원래대로 → 같은 루틴으로 다시 교환 가능")
    void cancelAcceptedBeforeStart() throws Exception {
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(2));
        swapAction(mina, swapId, "accept").andExpect(status().isOk());
        mockMvc.perform(get("/api/me/trials").header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.activeCount").value(1));

        nextDay(); // 시작 전날
        relogin();
        swapAction(mina, swapId, "cancel").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELED"))
                .andExpect(jsonPath("$.myTrial.status").value("CANCELED"))
                .andExpect(jsonPath("$.partnerTrial.status").value("CANCELED"));

        assertThat(jdbcTemplate.queryForList("SELECT status FROM trials", String.class))
                .containsExactly("CANCELED", "CANCELED");
        mockMvc.perform(get("/api/me/trials").header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.activeCount").value(0));
        requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));
    }

    @Test
    @DisplayName("만료: 답하지 않은 채 시작일이 됨 → 목록에 '만료됨', 수락·취소 409(만료 안내) → 새로 신청하면 지난 신청은 EXPIRED로 저장")
    void expiresOnStartDate() throws Exception {
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));

        nextDay(); // 시작일
        relogin();
        mySwaps(mina).andExpect(jsonPath("$.items[0].status").value("EXPIRED"))
                .andExpect(jsonPath("$.items[0].statusLabel").value("만료됨"));
        swapAction(mina, swapId, "accept").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("만료된 신청")));
        swapAction(tae, swapId, "cancel").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("만료된 신청")));
        assertThat(count("trials")).isZero();

        long again = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));
        assertThat(swapStatusInDb(swapId)).isEqualTo("EXPIRED");
        assertThat(swapStatusInDb(again)).isEqualTo("REQUESTED");
    }

    // ───────────── 권한 위반 ─────────────

    @Test
    @DisplayName("권한 위반: 토큰 없이 신청 → 401 / 친구가 아닌 사람에게 신청 → 403 / 남의 루틴을 내 루틴 자리에 넣음 → 403, 교환 0건")
    void requestPermissions() throws Exception {
        String junho = signupAndLogin("junho@example.com", "준호");
        long junhoId = idOf("junho@example.com");
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        long junhoRoutine = createRoutine(junho, simple("준호 7일", 7));
        LocalDate start = today().plusDays(1);

        mockMvc.perform(post("/api/swaps").contentType(MediaType.APPLICATION_JSON)
                        .content(json("partnerId", minaId, "myRoutineId", taeRoutine, "partnerRoutineId", minaRoutine,
                                "durationDays", 3, "startDate", start.toString())))
                .andExpect(status().isUnauthorized());
        swapRequest(tae, junhoId, taeRoutine, junhoRoutine, 3, start).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("친구에게만 교환을 신청할 수 있습니다. 먼저 친구 요청을 보내 주세요."));
        swapRequest(tae, minaId, minaRoutine, minaRoutine, 3, start).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("내가 만든 루틴으로만 교환을 신청할 수 있습니다."));
        assertThat(count("swaps")).isZero();
    }

    @Test
    @DisplayName("권한 위반: 신청자가 자기 신청을 수락·거절 → 403 / 당사자가 아닌 사람이 수락·거절·취소 → 403 / 받은 사람이 취소 → 403 / 없는 번호 → 404, 교환은 REQUESTED 그대로")
    void actionPermissions() throws Exception {
        String junho = signupAndLogin("junho@example.com", "준호");
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));

        swapAction(tae, swapId, "accept").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("교환 신청은 받은 사람만 수락할 수 있습니다."));
        swapAction(tae, swapId, "reject").andExpect(status().isForbidden());
        for (String action : new String[]{"accept", "reject", "cancel"}) {
            swapAction(junho, swapId, action).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("내 교환만 수락·거절·취소할 수 있습니다."));
        }
        swapAction(mina, swapId, "cancel").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("받은 교환 신청은 거절로 처리해 주세요."));
        swapAction(mina, 9999, "accept").andExpect(status().isNotFound());

        assertThat(swapStatusInDb(swapId)).isEqualTo("REQUESTED");
        assertThat(count("trials")).isZero();
        mySwaps(junho).andExpect(jsonPath("$.items.length()").value(0)); // 남의 교환은 목록에도 없다
    }

    // ───────────── 입력·상태 오류 ─────────────

    @Test
    @DisplayName("입력 오류: 교환 기간 5일·분야가 다른 루틴·2일 루틴으로 3일 교환·시작일 오늘과 8일 후·나 자신·민아 것이 아닌 공개 루틴·기간 빠짐 → 400 / 민아의 비공개 루틴 → 404, 교환 0건")
    void invalidRequests() throws Exception {
        String junho = signupAndLogin("junho@example.com", "준호");
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        long minaWorkout = createRoutine(mina, workout("민아 운동", 7));
        long minaShort = createRoutine(mina, simple("민아 2일", 2));
        long minaPrivate = createRoutine(mina, simple("민아 비공개", 7));
        setVisibility(mina, minaPrivate, "PRIVATE");
        long junhoRoutine = createRoutine(junho, simple("준호 7일", 7));
        LocalDate start = today().plusDays(1);

        swapRequest(tae, minaId, taeRoutine, minaRoutine, 5, start).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("교환 기간은 1·3·7일 중에서 골라 주세요."));
        swapRequest(tae, minaId, taeRoutine, minaWorkout, 3, start).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("같은 분야의 루틴끼리만 교환할 수 있습니다. (내 루틴: 공부, 민아님의 루틴: 운동)"));
        swapRequest(tae, minaId, taeRoutine, minaShort, 3, start).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("교환 기간(3일)보다 짧은 루틴은 교환에 쓸 수 없습니다. (민아님의 루틴: 2일)"));
        swapRequest(tae, minaId, taeRoutine, minaRoutine, 3, today()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DATE_NOT_ALLOWED"));
        swapRequest(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(8)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DATE_NOT_ALLOWED"));
        swapRequest(tae, taeId, taeRoutine, taeRoutine, 3, start).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("나 자신과는 교환할 수 없습니다. 친구를 골라 주세요."));
        swapRequest(tae, minaId, taeRoutine, junhoRoutine, 3, start).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("민아님의 루틴이 아닙니다")));
        mockMvc.perform(post("/api/swaps").header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("partnerId", minaId, "myRoutineId", taeRoutine, "partnerRoutineId", minaRoutine,
                                "startDate", start.toString())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        swapRequest(tae, minaId, taeRoutine, minaPrivate, 3, start).andExpect(status().isNotFound());

        assertThat(count("swaps")).isZero();
    }

    @Test
    @DisplayName("상태 오류: 비공개인 내 루틴으로 신청 → 409 / 같은 두 사람 사이 진행 중인 교환 → 보낸 신청 대기·받은 신청 있음·수락된 교환마다 다른 409 안내")
    void stateConflictsOnRequest() throws Exception {
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long taePrivate = createRoutine(tae, simple("태형 비공개", 7));
        setVisibility(tae, taePrivate, "PRIVATE");
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        LocalDate start = today().plusDays(1);

        swapRequest(tae, minaId, taePrivate, minaRoutine, 3, start).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("공개 중인 루틴으로만 교환할 수 있습니다. 내 루틴을 공개로 바꾼 뒤 신청해 주세요."));

        long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, start);
        swapRequest(tae, minaId, taeRoutine, minaRoutine, 1, start).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("민아님에게 보낸 교환 신청이 아직 답을 기다리고 있습니다")));
        swapRequest(mina, taeId, minaRoutine, taeRoutine, 3, start).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("태형님이 보낸 교환 신청이 있습니다. 받은 신청에서 수락하거나 거절해 주세요."));

        swapAction(mina, swapId, "accept").andExpect(status().isOk());
        swapRequest(mina, taeId, minaRoutine, taeRoutine, 3, start).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("태형님과 진행 중인 교환이 있습니다. 두 도전이 모두 끝나면 다시 신청할 수 있습니다."));
        assertThat(count("swaps")).isEqualTo(1);
    }

    @Test
    @DisplayName("상태 오류: 신청 뒤 받은 사람이 자기 루틴을 비공개로 → 수락 409, 다시 공개 → 수락 200 / 신청 뒤 기간을 줄임 → 수락 409 / 신청에 쓴 루틴 삭제 → DELETED로 남고 수락 409")
    void routineChangedAfterRequest() throws Exception {
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));

        setVisibility(mina, minaRoutine, "PRIVATE");
        swapAction(mina, swapId, "accept").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("내 루틴이 공개 상태가 아니라서")));
        setVisibility(mina, minaRoutine, "PUBLIC");
        swapAction(mina, swapId, "accept").andExpect(status().isOk());

        // 준호와 교환: 신청 뒤 태형이 루틴 기간을 7일 → 2일로 줄임 (도전 기록이 없어서 고칠 수 있음)
        String junho = signupAndLogin("junho@example.com", "준호");
        long junhoId = idOf("junho@example.com");
        makeFriends(tae, junho, "준호");
        long junhoRoutine = createRoutine(junho, simple("준호 7일", 7));
        long shrinking = createRoutine(tae, simple("태형 줄일 루틴", 7));
        long second = requestSwap(tae, junhoId, shrinking, junhoRoutine, 3, today().plusDays(1));
        mockMvc.perform(put("/api/routines/{id}", shrinking).header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(simple("태형 줄인 루틴", 2))))
                .andExpect(status().isOk());
        swapAction(junho, second, "accept").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("교환 기간(3일)보다 짧아져")));
        swapAction(tae, second, "cancel").andExpect(status().isOk());

        // 신청에 쓴 루틴 삭제: 교환이 가리키고 있어서 실제로 지우지 않고 DELETED로 남김
        long deleting = createRoutine(tae, simple("태형 지울 루틴", 7));
        long third = requestSwap(tae, junhoId, deleting, junhoRoutine, 3, today().plusDays(1));
        mockMvc.perform(delete("/api/routines/{id}", deleting).header(AUTHORIZATION, bearer(tae)))
                .andExpect(status().isNoContent());
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM routines WHERE id = ?", String.class, deleting))
                .isEqualTo("DELETED");
        swapAction(junho, third, "accept").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("태형님의 루틴이 비공개가 되거나 삭제되어")));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM trials WHERE swap_id IN (?, ?)", Integer.class,
                second, third)).isZero();
    }

    @Test
    @DisplayName("입력·상태 오류: 요일 루틴으로 화요일(12/8) 시작 교환 신청 → 400 DATE_NOT_ALLOWED와 가장 가까운 월요일(12/14) 안내, 교환 0건 "
            + "/ 월요일 시작은 201 / 일수 루틴끼리 화요일 시작으로 신청한 뒤 받은 사람이 요일 루틴으로 바꿈 → 수락 409, 교환 도전 0건")
    void weekRoutineSwapStartsOnMonday() throws Exception {
        long taeWeek = createRoutine(tae, weekRoutine("태형 주 6일", "WORKOUT", 1));
        long minaDays = createRoutine(mina, workout("민아 7일", 7));

        swapRequest(tae, minaId, taeWeek, minaDays, 3, today().plusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DATE_NOT_ALLOWED"))
                .andExpect(jsonPath("$.message").value(
                        "요일 루틴으로 하는 교환은 월요일에만 시작할 수 있습니다. (가장 가까운 월요일: 2026-12-14)"));
        assertThat(count("swaps")).isZero();
        long monday = requestSwap(tae, minaId, taeWeek, minaDays, 3, today().plusDays(7));
        swapAction(tae, monday, "cancel").andExpect(status().isOk());

        // 일수 루틴끼리 화요일 시작 → 신청 뒤 민아가 자기 루틴을 요일 루틴(7일)으로 바꿈 (도전 기록이 없어서 고칠 수 있음)
        long taeDays = createRoutine(tae, workout("태형 7일", 7));
        long tuesday = requestSwap(tae, minaId, taeDays, minaDays, 3, today().plusDays(1));
        mockMvc.perform(put("/api/routines/{id}", minaDays).header(AUTHORIZATION, bearer(mina))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(with(workout("민아 7일", 7), "scheduleType", "WEEK"))))
                .andExpect(status().isOk());
        swapAction(mina, tuesday, "accept").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("요일 루틴으로 바뀌어, 월요일이 아닌 시작일(2026-12-08)")));
        assertThat(swapStatusInDb(tuesday)).isEqualTo("REQUESTED");
        assertThat(count("trials")).isZero();
    }

    @Test
    @DisplayName("상태 오류: 이미 따라 하는 중인 상대 루틴으로 신청 → 409 / 상대가 내 루틴을 하는 중 → 409 / 신청 뒤 받은 사람의 동시 도전이 10개가 됨 → 수락 409, 교환 REQUESTED·교환 도전 0건")
    void slotConflicts() throws Exception {
        String junho = signupAndLogin("junho@example.com", "준호");
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        LocalDate start = today().plusDays(1);

        long taeFollow = startTrial(tae, minaRoutine, today());
        swapRequest(tae, minaId, taeRoutine, minaRoutine, 3, start).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("이미 이 루틴(민아 7일)에 도전하고 있습니다")));
        quitTrial(tae, taeFollow).andExpect(status().isOk());

        long minaFollow = startTrial(mina, taeRoutine, today());
        swapRequest(tae, minaId, taeRoutine, minaRoutine, 3, start).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("민아님이 이미 내 루틴(태형 7일)에 도전하고 있습니다")));
        quitTrial(mina, minaFollow).andExpect(status().isOk());

        // 민아가 준호의 루틴 9개를 따라 하는 중에 신청 → 그 뒤 10개째를 시작 → 수락하면 11개가 되므로 409
        for (int i = 1; i <= 10; i++) {
            long routine = createRoutine(junho, simple("준호 루틴 " + i, 3));
            if (i == 10) {
                long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, start);
                startTrial(mina, routine, today());
                swapAction(mina, swapId, "accept").andExpect(status().isConflict())
                        .andExpect(jsonPath("$.message").value(containsString("동시에 진행할 수 있는 도전은 10개까지")));
                assertThat(swapStatusInDb(swapId)).isEqualTo("REQUESTED");
                assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM trials WHERE swap_id = ?",
                        Integer.class, swapId)).isZero();
            } else {
                startTrial(mina, routine, today());
            }
        }
    }

    @Test
    @DisplayName("상태 오류: 교환 도전을 시작 전에 그만두기 → 409(교환 취소 안내) / 시작한 교환 취소 → 409(그만두기 안내) / 거절된 교환 취소 → 409 / 신청 뒤 친구 삭제 → 수락 409")
    void lifecycleConflicts() throws Exception {
        long taeRoutine = createRoutine(tae, simple("태형 7일", 7));
        long minaRoutine = createRoutine(mina, simple("민아 7일", 7));
        long swapId = requestSwap(tae, minaId, taeRoutine, minaRoutine, 3, today().plusDays(1));
        swapAction(mina, swapId, "accept").andExpect(status().isOk());
        long taeTrial = trialIdOf(swapId, taeId);

        quitTrial(tae, taeTrial).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("교환 도전은 시작 전에 교환 취소로 그만둘 수 있습니다."));
        nextDay(); // 시작일
        relogin();
        swapAction(tae, swapId, "cancel").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("이미 시작한 교환은 취소할 수 없습니다")));

        // 준호와: 거절된 교환은 취소할 수 없음, 신청 뒤 친구를 끊으면 수락할 수 없음
        String junho = signupAndLogin("junho@example.com", "준호");
        long junhoId = idOf("junho@example.com");
        makeFriends(tae, junho, "준호");
        long junhoRoutine = createRoutine(junho, simple("준호 7일", 7));
        long other = createRoutine(tae, simple("태형 다른 7일", 7));
        long rejected = requestSwap(tae, junhoId, other, junhoRoutine, 3, today().plusDays(1));
        swapAction(junho, rejected, "reject").andExpect(status().isOk());
        swapAction(tae, rejected, "cancel").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 끝난 교환입니다. 새로고침 후 다시 확인해 주세요."));

        long pending = requestSwap(tae, junhoId, other, junhoRoutine, 3, today().plusDays(1));
        String friends = body(mockMvc.perform(get("/api/friends").header(AUTHORIZATION, bearer(tae))));
        List<Number> friendshipIds = JsonPath.read(friends, "$.items[?(@.user.nickname == '준호')].id");
        mockMvc.perform(delete("/api/friends/{id}", friendshipIds.getFirst().longValue()).header(AUTHORIZATION, bearer(tae)))
                .andExpect(status().isNoContent());
        swapAction(junho, pending, "accept").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("친구 관계가 끊어져서")));
    }

    private void relogin() throws Exception {
        tae = loginToken("tae@example.com");
        mina = loginToken("mina@example.com");
    }

    private void setVisibility(String token, long routineId, String visibility) throws Exception {
        mockMvc.perform(patch("/api/routines/{id}/visibility", routineId).header(AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("visibility", visibility)))
                .andExpect(status().isOk());
    }
}
