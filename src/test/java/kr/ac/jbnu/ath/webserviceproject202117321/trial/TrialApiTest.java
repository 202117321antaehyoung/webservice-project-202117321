package kr.ac.jbnu.ath.webserviceproject202117321.trial;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.day;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.dayOf;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.everyday;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.item;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.restDay;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.routine;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.routineOf;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.simple;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.weekRoutine;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.with;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.jayway.jsonpath.JsonPath;
import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

/**
 * 따라 하기(도전) API 테스트 (M3-2).
 * 테스트 이름은 "검증 상황: 준비 → 동작 → 예상 결과" 순서 (보고서 04장 표의 재료).
 * 테스트 시계의 오늘은 2026-12-07(월)이고, nextDay()로 하루씩 옮긴다.
 */
@DisplayName("따라 하기 API")
class TrialApiTest extends ApiTestSupport {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String tae;   // 루틴 작성자
    private String mina;  // 따라 하는 사람
    private String junho; // 다른 사용자

    @BeforeEach
    void users() throws Exception {
        tae = signupAndLogin("tae@example.com", "태형");
        mina = signupAndLogin("mina@example.com", "민아");
        junho = signupAndLogin("junho@example.com", "준호");
    }

    // ───────────── 정상 처리 ─────────────

    @Test
    @DisplayName("정상: 3일 루틴 따라 하기 → 201, 시작할 때 할 일·걸리는 시간 복사(스냅샷)·일차 기록 3행, 오늘이 1일차·상태 진행 중")
    void startFollow() throws Exception {
        long routineId = createRoutine(tae, routineOf("토익 3일", "STUDY", List.of(
                dayOf(item("단어 50개", 30), item("듣기 1회", 20)),
                day("문법 1장"),
                day("모의고사 1회"))));

        startTrialRequest(mina, routineId, today())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.trial.routineId").value(routineId))
                .andExpect(jsonPath("$.trial.routineTitle").value("토익 3일"))
                .andExpect(jsonPath("$.trial.categoryLabel").value("공부"))
                .andExpect(jsonPath("$.trial.mode").value("FOLLOW"))
                .andExpect(jsonPath("$.trial.scope").value("FULL"))
                .andExpect(jsonPath("$.trial.status").value("ACTIVE"))
                .andExpect(jsonPath("$.trial.statusLabel").value("진행 중"))
                .andExpect(jsonPath("$.trial.startDate").value("2026-12-07"))
                .andExpect(jsonPath("$.trial.endDate").value("2026-12-09"))
                .andExpect(jsonPath("$.trial.todayDayNo").value(1))
                .andExpect(jsonPath("$.trial.workDays").value(3))
                .andExpect(jsonPath("$.trial.doneDays").value(0))
                .andExpect(jsonPath("$.trial.achievementRate").value(0))
                .andExpect(jsonPath("$.days", hasSize(3)))
                .andExpect(jsonPath("$.days[0].state").value("TODAY"))
                .andExpect(jsonPath("$.days[0].totalCount").value(2))
                .andExpect(jsonPath("$.days[0].requiredCount").value(2))
                .andExpect(jsonPath("$.days[0].items[0].content").value("단어 50개"))
                .andExpect(jsonPath("$.days[0].items[0].minutes").value(30))
                .andExpect(jsonPath("$.days[0].items[0].checked").value(false))
                .andExpect(jsonPath("$.days[0].items[1].minutes").value(20))
                .andExpect(jsonPath("$.days[1].state").value("UPCOMING"))
                .andExpect(jsonPath("$.days[2].date").value("2026-12-09"));

        assertThat(count("trials")).isEqualTo(1);
        assertThat(count("trial_days")).isEqualTo(3);
        assertThat(count("trial_items")).isEqualTo(4);
    }

    @Test
    @DisplayName("정상: 3일 루틴 1·2·3일차를 그날 체크·완료 → 마지막 일차 완료 즉시 완주(COMPLETED), 달성률 100% → 같은 루틴 다시 시작 가능")
    void completeAllDays() throws Exception {
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        long trialId = startTrial(mina, routineId, today());

        doDay(mina, trialId, 1);
        nextDay();
        doDay(mina, trialId, 2);
        nextDay();
        checkAll(mina, trialId, 3);
        complete(mina, trialId, 3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.statusLabel").value("완주"))
                .andExpect(jsonPath("$.doneDays").value(3))
                .andExpect(jsonPath("$.achievementRate").value(100))
                .andExpect(jsonPath("$.endedAt", startsWith("2026-12-09T09:00")));

        assertThat(dbString("SELECT status FROM trials WHERE id = ?", trialId)).isEqualTo("COMPLETED");
        assertThat(dbString("SELECT active_key FROM trials WHERE id = ?", trialId)).isNull();
        // 끝난 루틴은 다시 도전할 수 있다
        startTrialRequest(mina, routineId, today()).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("정상: 5일 루틴에서 2일차를 놓침 → 3일차 체크·완료 가능(도전 계속), 상세에서 2일차는 놓침 → 5일차를 완료하면 완주, 달성률 80%")
    void missedDayContinues() throws Exception {
        long routineId = createRoutine(tae, simple("5일 루틴", 5));
        long trialId = startTrial(mina, routineId, today());

        doDay(mina, trialId, 1);
        nextDay();             // 2일차: 아무것도 하지 않음
        nextDay();
        doDay(mina, trialId, 3);

        mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trial.status").value("ACTIVE"))
                .andExpect(jsonPath("$.trial.todayDayNo").value(3))
                .andExpect(jsonPath("$.trial.achievementRate").value(40))
                .andExpect(jsonPath("$.days[0].state").value("DONE"))
                .andExpect(jsonPath("$.days[1].state").value("MISSED"))
                .andExpect(jsonPath("$.days[1].stateLabel").value("놓침"))
                .andExpect(jsonPath("$.days[2].state").value("DONE"))
                .andExpect(jsonPath("$.days[3].state").value("UPCOMING"));

        nextDay();
        doDay(mina, trialId, 4);
        nextDay();
        checkAll(mina, trialId, 5);
        complete(mina, trialId, 5)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.statusLabel").value("완주"))
                .andExpect(jsonPath("$.workDays").value(5))
                .andExpect(jsonPath("$.doneDays").value(4))
                .andExpect(jsonPath("$.achievementRate").value(80));
    }

    @Test
    @DisplayName("정상: 마지막 일차를 놓친 채 날짜가 지남 → 다음 날 조회하면 완주로 보이고(DB는 아직 ACTIVE) → 같은 루틴을 다시 시작하는 요청 때 COMPLETED로 저장(끝난 시각은 다음 날 0시)")
    void settleByDate() throws Exception {
        long routineId = createRoutine(tae, simple("2일 루틴", 2));
        long trialId = startTrial(mina, routineId, today());
        doDay(mina, trialId, 1);
        nextDay();             // 2일차(마지막 일차)를 놓침
        nextDay();             // 12/9: 마지막 일차의 날짜가 지남

        mockMvc.perform(get("/api/me/trials").header(AUTHORIZATION, bearer(mina)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeCount").value(0))
                .andExpect(jsonPath("$.items[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.items[0].statusLabel").value("완주"))
                .andExpect(jsonPath("$.items[0].achievementRate").value(50))
                .andExpect(jsonPath("$.items[0].todayDayNo").doesNotExist())
                .andExpect(jsonPath("$.items[0].endedAt", startsWith("2026-12-09T00:00")));
        // 조회는 DB를 바꾸지 않는다
        assertThat(dbString("SELECT status FROM trials WHERE id = ?", trialId)).isEqualTo("ACTIVE");

        // 같은 루틴 다시 시작: 시작 처리 중에 지난 도전을 먼저 완주로 저장해서 active_key가 비워지므로 성공
        startTrialRequest(mina, routineId, today()).andExpect(status().isCreated());

        assertThat(dbString("SELECT status FROM trials WHERE id = ?", trialId)).isEqualTo("COMPLETED");
        assertThat(dbString("SELECT active_key FROM trials WHERE id = ?", trialId)).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT ended_at FROM trials WHERE id = ?", LocalDateTime.class, trialId))
                .isEqualTo(LocalDateTime.of(2026, 12, 9, 0, 0));
    }

    @Test
    @DisplayName("정상: 쉬는 날이 있는 3일 루틴(2일차 쉼) → 일차 기록 2행, 2일차는 쉬는 날이고 완료 요청 409 → 1·3일차만 완료해도 완주, 달성률 100%")
    void restDayIsSkipped() throws Exception {
        long routineId = createRoutine(tae, routine("격일 달리기", "WORKOUT", 30,
                List.of(day("달리기 3km"), restDay(), day("달리기 5km"))));

        ResultActions started = startTrialRequest(mina, routineId, today())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.trial.workDays").value(2))
                .andExpect(jsonPath("$.days[1].state").value("REST"))
                .andExpect(jsonPath("$.days[1].items", hasSize(0)))
                .andExpect(jsonPath("$.days[1].requiredCount").value(0));
        long trialId = ((Number) JsonPath.read(body(started), "$.trial.id")).longValue();
        assertThat(count("trial_days")).isEqualTo(2);

        doDay(mina, trialId, 1);
        nextDay();
        mockMvc.perform(get("/api/me/trials").header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.items[0].todayDayNo").value(2))
                .andExpect(jsonPath("$.items[0].todayRest").value(true));
        complete(mina, trialId, 2)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("오늘은 쉬는 날이라 완료할 할 일이 없습니다."));

        nextDay();
        checkAll(mina, trialId, 3);
        complete(mina, trialId, 3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.doneDays").value(2))
                .andExpect(jsonPath("$.achievementRate").value(100));
    }

    @Test
    @DisplayName("정상: 내일 시작으로 따라 하기 → 예정으로 보임 → 오늘 체크·완료 409(시작 전) → 그만두기 → 취소(CANCELED), 같은 루틴 다시 시작 가능")
    void upcomingThenCancel() throws Exception {
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        ResultActions started = startTrialRequest(mina, routineId, today().plusDays(1))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.trial.upcoming").value(true))
                .andExpect(jsonPath("$.trial.statusLabel").value("예정"))
                .andExpect(jsonPath("$.trial.todayDayNo").doesNotExist())
                .andExpect(jsonPath("$.days[0].state").value("UPCOMING"));
        long trialId = ((Number) JsonPath.read(body(started), "$.trial.id")).longValue();
        long itemId = itemIds(mina, trialId, 1).getFirst();

        check(mina, trialId, itemId, true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("아직 시작 전인 도전입니다. 시작일(2026-12-08)부터 할 수 있습니다."));
        complete(mina, trialId, 1).andExpect(status().isConflict());

        quit(mina, trialId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELED"))
                .andExpect(jsonPath("$.statusLabel").value("취소"));
        assertThat(dbString("SELECT active_key FROM trials WHERE id = ?", trialId)).isNull();
        startTrialRequest(mina, routineId, today()).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("정상: 5일 루틴 1일차 완료 후 2일차에 그만두기 → 중도 포기(QUIT), 달성률 20%(남은 일차는 못 한 것으로), 2일차부터 그만둠으로 표시")
    void quitAfterStart() throws Exception {
        long routineId = createRoutine(tae, simple("5일 루틴", 5));
        long trialId = startTrial(mina, routineId, today());
        doDay(mina, trialId, 1);
        nextDay();

        quit(mina, trialId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("QUIT"))
                .andExpect(jsonPath("$.statusLabel").value("중도 포기"))
                .andExpect(jsonPath("$.doneDays").value(1))
                .andExpect(jsonPath("$.achievementRate").value(20));

        mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.days[0].state").value("DONE"))
                .andExpect(jsonPath("$.days[1].state").value("STOPPED"))
                .andExpect(jsonPath("$.days[4].state").value("STOPPED"));
        quit(mina, trialId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 끝난 도전입니다."));
    }

    @Test
    @DisplayName("정상: 내 도전 목록 → 진행 중 → 예정 → 끝난 것 순서, 진행 중 개수(예정 포함) n/10, 오늘 일차 완료 여부 표시")
    void myTrialsOrder() throws Exception {
        long r1 = createRoutine(tae, simple("진행 중 루틴", 3));
        long r2 = createRoutine(tae, simple("예정 루틴", 3));
        long r3 = createRoutine(tae, simple("그만둘 루틴", 3));
        long ended = startTrial(mina, r3, today());
        quit(mina, ended).andExpect(status().isOk());
        long upcoming = startTrial(mina, r2, today().plusDays(2));
        long inProgress = startTrial(mina, r1, today());
        doDay(mina, inProgress, 1);

        mockMvc.perform(get("/api/me/trials").header(AUTHORIZATION, bearer(mina)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeCount").value(2))
                .andExpect(jsonPath("$.maxActive").value(10))
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.items[0].id").value(inProgress))
                .andExpect(jsonPath("$.items[0].todayDayNo").value(1))
                .andExpect(jsonPath("$.items[0].todayDone").value(true))
                .andExpect(jsonPath("$.items[1].id").value(upcoming))
                .andExpect(jsonPath("$.items[1].statusLabel").value("예정"))
                .andExpect(jsonPath("$.items[2].id").value(ended))
                .andExpect(jsonPath("$.items[2].statusLabel").value("중도 포기"));
    }

    @Test
    @DisplayName("정상: 따라 하기 시작 뒤 작성자가 제목·할 일을 고침 → 내 도전의 제목과 체크리스트는 시작할 때 그대로(스냅샷)")
    void snapshotIsNotAffectedByEdit() throws Exception {
        long routineId = createRoutine(tae, simple("처음 제목", 3));
        long trialId = startTrial(mina, routineId, today());

        mockMvc.perform(put("/api/routines/{id}", routineId)
                        .header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(routine("바뀐 제목", "STUDY", 30,
                                List.of(day("새 할 일"), day("새 할 일"), day("새 할 일"))))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.trial.routineTitle").value("처음 제목"))
                .andExpect(jsonPath("$.days[0].items[0].content").value("1일차 할 일"));
    }

    // ───────────── 인증·권한 위반 ─────────────

    @Test
    @DisplayName("인증·권한 위반: 토큰 없이 따라 하기 → 401, 도전 0건")
    void startWithoutToken() throws Exception {
        long routineId = createRoutine(tae, simple("3일 루틴", 3));

        mockMvc.perform(post("/api/trials")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("routineId", routineId, "startDate", today().toString())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REQUIRED"));
        assertThat(count("trials")).isZero();
    }

    @Test
    @DisplayName("인증·권한 위반: 남의 도전을 보기·체크·완료·그만두기 → 모두 403, 체크·완료 일차 수·상태 그대로")
    void othersTrialIsForbidden() throws Exception {
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        long trialId = startTrial(mina, routineId, today());
        long itemId = itemIds(mina, trialId, 1).getFirst();

        mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(junho)))
                .andExpect(status().isForbidden());
        check(junho, trialId, itemId, true)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        complete(junho, trialId, 1).andExpect(status().isForbidden());
        quit(junho, trialId).andExpect(status().isForbidden());

        mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.trial.status").value("ACTIVE"))
                .andExpect(jsonPath("$.trial.doneDays").value(0))
                .andExpect(jsonPath("$.days[0].items[0].checked").value(false));
    }

    // ───────────── 내 루틴 하기 (12-5) ─────────────

    @Test
    @DisplayName("정상(내 루틴 하기): 작성자가 자기 비공개 루틴 시작 → 201, ownRoutine true·FULL / 관리자가 숨긴 내 루틴 시작 → 409, 도전은 1건만")
    void ownerCanFollowOwnRoutine() throws Exception {
        long routineId = createRoutine(tae, simple("내 루틴", 3));
        mockMvc.perform(patch("/api/routines/{id}/visibility", routineId)
                        .header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("visibility", "PRIVATE")))
                .andExpect(status().isOk());

        // 비공개여도 내 루틴이면 시작할 수 있다 (나만 쓰는 플래너)
        startTrialRequest(tae, routineId, today())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.trial.ownRoutine").value(true))
                .andExpect(jsonPath("$.trial.mode").value("FOLLOW"))
                .andExpect(jsonPath("$.trial.scope").value("FULL"))
                .andExpect(jsonPath("$.review.canWrite").value(false));

        // 관리자가 숨긴 루틴은 작성자도 시작할 수 없다
        long hidden = createRoutine(tae, simple("숨긴 루틴", 3));
        jdbcTemplate.update("UPDATE routines SET status = 'HIDDEN', hidden_reason = '테스트' WHERE id = ?", hidden);
        startTrialRequest(tae, hidden, today())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("관리자가 숨긴 루틴은 시작할 수 없습니다."));
        assertThat(count("trials")).isEqualTo(1);
    }

    @Test
    @DisplayName("내 루틴 하기는 공개 숫자·잠금·후기에서 빠짐: 작성자만 하는 중 → 진행 중 0명·hasTrials false·기간 변경 200 "
            + "→ 다른 사람이 시작 → 진행 중 1명·hasTrials true·기간 변경 409 → 작성자가 끝까지 해도 끝난 도전 0건·작성자 기록 0건·"
            + "1일차는 1명 중 0명, 후기 403")
    void ownRoutineTrialStaysOutOfPublicNumbers() throws Exception {
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        long own = startTrial(tae, routineId, today());
        mockMvc.perform(get("/api/routines/{id}", routineId).header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.stats.activeCount").value(0))
                .andExpect(jsonPath("$.hasTrials").value(false));
        // 내 도전만 있으면 분야·기간을 바꿀 수 있다 (내 도전은 시작할 때 복사한 3일 그대로)
        updateRoutine(routineId, simple("3일 루틴", 4)).andExpect(status().isOk());

        startTrial(mina, routineId, today());
        mockMvc.perform(get("/api/routines/{id}", routineId).header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.stats.activeCount").value(1))
                .andExpect(jsonPath("$.hasTrials").value(true));
        updateRoutine(routineId, simple("3일 루틴", 5))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(startsWith("다른 사람의 도전 기록이 있는 루틴은")));

        // 작성자는 3일을 모두 해내고, 민아는 아무것도 하지 않음
        doDay(tae, own, 1);
        nextDay();
        doDay(tae, own, 2);
        nextDay();
        doDay(tae, own, 3);

        long taeId = dbInt("SELECT id FROM users WHERE email = ?", "tae@example.com");
        mockMvc.perform(get("/api/routines/{id}", routineId))
                .andExpect(jsonPath("$.stats.endedCount").value(0))
                .andExpect(jsonPath("$.stats.activeCount").value(1))
                .andExpect(jsonPath("$.dayStats[0].reached").value(1)) // 민아만 맞음 (작성자 제외)
                .andExpect(jsonPath("$.dayStats[0].done").value(0));
        mockMvc.perform(get("/api/users/{id}/routines", taeId))
                .andExpect(jsonPath("$.record.endedCount").value(0));

        mockMvc.perform(get("/api/trials/{id}", own).header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.trial.status").value("COMPLETED"))
                .andExpect(jsonPath("$.trial.ownRoutine").value(true))
                .andExpect(jsonPath("$.review.canWrite").value(false));
        reviewRequest(tae, own, true, "좋았어요")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(startsWith("내 루틴에는 후기·하트를 남길 수 없습니다.")));
        assertThat(count("reviews")).isZero();
    }

    // ───────────── 입력·상태 오류 ─────────────

    @Test
    @DisplayName("입력·상태 오류: 비공개 루틴·없는 루틴 따라 하기 → 404")
    void privateOrMissingRoutine() throws Exception {
        long routineId = createRoutine(tae, simple("비공개 루틴", 3));
        mockMvc.perform(patch("/api/routines/{id}/visibility", routineId)
                        .header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("visibility", "PRIVATE")))
                .andExpect(status().isOk());

        startTrialRequest(mina, routineId, today())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("루틴을 찾을 수 없습니다."));
        startTrialRequest(mina, 9999, today()).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("입력·상태 오류: 시작일이 어제·8일 후 → 400 DATE_NOT_ALLOWED / 오늘·7일 후는 시작 가능")
    void startDateRange() throws Exception {
        long a = createRoutine(tae, simple("루틴 A", 3));
        long b = createRoutine(tae, simple("루틴 B", 3));

        startTrialRequest(mina, a, today().minusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DATE_NOT_ALLOWED"))
                .andExpect(jsonPath("$.message").value("시작일은 오늘(2026-12-07)부터 7일 후(2026-12-14)까지 고를 수 있습니다."));
        startTrialRequest(mina, a, today().plusDays(8)).andExpect(status().isBadRequest());

        startTrialRequest(mina, a, today()).andExpect(status().isCreated());
        startTrialRequest(mina, b, today().plusDays(7)).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("입력·상태 오류: 요일 루틴을 화요일(12/8)에 시작 → 400 DATE_NOT_ALLOWED와 가장 가까운 월요일 안내, 도전 0건 "
            + "/ 월요일(오늘 12/7, 다음 주 12/14)은 시작 가능")
    void weekRoutineStartsOnMonday() throws Exception {
        long week = createRoutine(tae, weekRoutine("주 6일 홈트", "WORKOUT", 1));

        startTrialRequest(mina, week, today().plusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DATE_NOT_ALLOWED"))
                .andExpect(jsonPath("$.message").value("요일 루틴은 월요일에만 시작할 수 있습니다. (가장 가까운 월요일: 2026-12-07)"));
        assertThat(count("trials")).isZero();

        startTrialRequest(mina, week, today()).andExpect(status().isCreated());
        startTrialRequest(junho, week, today().plusDays(7)).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("정상: 마지막 일차가 쉬는 날인 요일 루틴(월~토 할 일, 일요일 쉼) → 6일차(토)까지 완료해도 진행 중, 7일차(일)는 쉬는 날 "
            + "→ 일요일이 지나면 완주, 달성률 100%")
    void weekRoutineEndingWithRestCompletesAfterLastDate() throws Exception {
        long week = createRoutine(tae, weekRoutine("주 6일 홈트", "WORKOUT", 1));
        long trialId = startTrial(mina, week, today());

        for (int dayNo = 1; dayNo <= 6; dayNo++) {
            doDay(mina, trialId, dayNo);
            nextDay();
        }
        mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.trial.status").value("ACTIVE"))
                .andExpect(jsonPath("$.trial.doneDays").value(6))
                .andExpect(jsonPath("$.days[6].state").value("REST"));

        nextDay();
        mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.trial.status").value("COMPLETED"))
                .andExpect(jsonPath("$.trial.achievementRate").value(100));
    }

    @Test
    @DisplayName("입력·상태 오류: 같은 루틴을 진행 중인데 다시 시작(다른 시작일) → 409, 도전 1건 그대로")
    void sameRoutineTwice() throws Exception {
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        startTrial(mina, routineId, today());

        startTrialRequest(mina, routineId, today().plusDays(3))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"))
                .andExpect(jsonPath("$.message", startsWith("이미 이 루틴에 도전하고 있습니다.")));
        assertThat(count("trials")).isEqualTo(1);
        // 다른 사람은 같은 루틴을 시작할 수 있다
        startTrialRequest(junho, routineId, today()).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("입력·상태 오류: 동시 도전 10개(예정 포함)인데 11번째 시작 → 409 → 하나를 그만두면 다시 시작 가능")
    void maxActiveTrials() throws Exception {
        List<Long> routineIds = new ArrayList<>();
        for (int i = 1; i <= 11; i++) {
            routineIds.add(createRoutine(tae, simple("루틴 " + i, 3)));
        }
        List<Long> trialIds = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            // 절반은 오늘, 절반은 내일 시작(예정)이어도 똑같이 센다
            trialIds.add(startTrial(mina, routineIds.get(i), today().plusDays(i % 2)));
        }

        startTrialRequest(mina, routineIds.get(10), today())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("동시에 진행할 수 있는 도전은 10개까지입니다.")));

        quit(mina, trialIds.getFirst()).andExpect(status().isOk());
        startTrialRequest(mina, routineIds.get(10), today()).andExpect(status().isCreated());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM trials WHERE status = 'ACTIVE'", Integer.class))
                .isEqualTo(10);
    }

    @Test
    @DisplayName("입력·상태 오류: 내일 일차를 오늘 완료·체크 → 409 / 놓친 어제 일차를 체크·완료 → 409 / 오늘 일차는 그대로 완료 가능")
    void onlyTodayCanBeChecked() throws Exception {
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        long trialId = startTrial(mina, routineId, today());
        long day1Item = itemIds(mina, trialId, 1).getFirst();
        long day2Item = itemIds(mina, trialId, 2).getFirst();

        complete(mina, trialId, 2)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("2일차는 아직 오지 않았습니다. 오늘은 1일차입니다."));
        check(mina, trialId, day2Item, true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("오늘(1일차) 할 일만 체크할 수 있습니다. 이 할 일은 2일차입니다."));

        nextDay(); // 1일차를 놓침
        check(mina, trialId, day1Item, true).andExpect(status().isConflict());
        complete(mina, trialId, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("지난 일차는 완료할 수 없습니다. 오늘은 2일차입니다."));

        doDay(mina, trialId, 2);
        mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.days[0].state").value("MISSED"))
                .andExpect(jsonPath("$.days[0].items[0].checked").value(false))
                .andExpect(jsonPath("$.days[1].state").value("DONE"));
    }

    @Test
    @DisplayName("입력·상태 오류: 할 일 5개 중 3개(60%) 체크하고 완료 → 409와 필요한 개수 안내 → 4개(70% 올림) 체크하면 완료")
    void seventyPercentRoundedUp() throws Exception {
        long routineId = createRoutine(tae, routine("하루 5가지", "LIFESTYLE", 60,
                List.of(day("기상", "물 한 잔", "스트레칭", "정리", "일기"))));
        long trialId = startTrial(mina, routineId, today());
        List<Long> ids = itemIds(mina, trialId, 1);

        check(mina, trialId, ids.get(0), true).andExpect(status().isOk());
        check(mina, trialId, ids.get(1), true).andExpect(status().isOk());
        check(mina, trialId, ids.get(2), true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkedCount").value(3))
                .andExpect(jsonPath("$.totalCount").value(5))
                .andExpect(jsonPath("$.requiredCount").value(4))
                .andExpect(jsonPath("$.canComplete").value(false));

        complete(mina, trialId, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("할 일의 70% 이상을 체크해야 완료할 수 있습니다. (5개 중 4개 이상, 지금 3개)"));
        assertThat(dbInt("SELECT done_days FROM trials WHERE id = ?", trialId)).isZero();

        check(mina, trialId, ids.get(3), true).andExpect(jsonPath("$.canComplete").value(true));
        complete(mina, trialId, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.doneDays").value(1))
                .andExpect(jsonPath("$.status").value("COMPLETED")); // 1일 루틴이라 1일차가 마지막 일차
    }

    @Test
    @DisplayName("입력·상태 오류: 완료한 일차의 할 일 해제 → 409 / 같은 일차 다시 완료 → 409, 완료 일차 수는 1 그대로")
    void doneDayIsLocked() throws Exception {
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        long trialId = startTrial(mina, routineId, today());
        long itemId = itemIds(mina, trialId, 1).getFirst();
        doDay(mina, trialId, 1);

        check(mina, trialId, itemId, false)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("오늘 일차는 이미 완료해서 체크를 바꿀 수 없습니다."));
        complete(mina, trialId, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("오늘 일차는 이미 완료했습니다."));

        assertThat(dbInt("SELECT done_days FROM trials WHERE id = ?", trialId)).isEqualTo(1);
        assertThat(dbInt("SELECT COUNT(*) FROM trial_days WHERE trial_id = ? AND done = TRUE", trialId)).isEqualTo(1);
    }

    @Test
    @DisplayName("입력·상태 오류: 완주한 도전에 다시 완료·그만두기 → 409")
    void completedTrialIsFinal() throws Exception {
        long routineId = createRoutine(tae, simple("하루 루틴", 1));
        long trialId = startTrial(mina, routineId, today());
        doDay(mina, trialId, 1);

        complete(mina, trialId, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 끝난 도전입니다."));
        quit(mina, trialId).andExpect(status().isConflict());
        assertThat(dbString("SELECT status FROM trials WHERE id = ?", trialId)).isEqualTo("COMPLETED");
    }

    @Test
    @DisplayName("입력·상태 오류: 내 도전 주소에 다른 사람 도전의 할 일 번호로 체크 → 404, 그 할 일은 그대로")
    void itemOfAnotherTrial() throws Exception {
        long r1 = createRoutine(tae, simple("루틴 1", 3));
        long r2 = createRoutine(tae, simple("루틴 2", 3));
        long minaTrial = startTrial(mina, r1, today());
        long junhoTrial = startTrial(junho, r2, today());
        long junhoItem = itemIds(junho, junhoTrial, 1).getFirst();

        check(mina, minaTrial, junhoItem, true)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("할 일을 찾을 수 없습니다."));
        assertThat(dbInt("SELECT COUNT(*) FROM trial_items WHERE checked = TRUE", null)).isZero();
    }

    @Test
    @DisplayName("입력·상태 오류: 체크 여부 없이 체크 → 400 / 시작일 형식이 틀림 → 400 / 루틴 번호 없이 시작 → 400")
    void badInput() throws Exception {
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        long trialId = startTrial(mina, routineId, today());
        long itemId = itemIds(mina, trialId, 1).getFirst();

        mockMvc.perform(patch("/api/trials/{id}/items/{itemId}", trialId, itemId)
                        .header(AUTHORIZATION, bearer(mina))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("체크 여부(checked)를 보내 주세요."));
        mockMvc.perform(post("/api/trials")
                        .header(AUTHORIZATION, bearer(junho))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("routineId", routineId, "startDate", "2026/12/07")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_INPUT"));
        mockMvc.perform(post("/api/trials")
                        .header(AUTHORIZATION, bearer(junho))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("startDate", today().toString())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("따라 할 루틴을 골라 주세요."));
    }

    // ───────────── 도전 기록이 있는 루틴의 수정·삭제 ─────────────

    @Test
    @DisplayName("입력·상태 오류: 도전 기록이 있는 7일 루틴(작성자 상세에 hasTrials true)의 기간·분야·기간 방식(일수 → 요일) 변경 → 409 "
            + "/ 이름·사이클(7일 → 1일)·할 일만 바꾸면 200")
    void routineWithTrialsKeepsCategoryAndDuration() throws Exception {
        long routineId = createRoutine(tae, simple("7일 루틴", 7));
        startTrial(mina, routineId, today());
        // 작성자의 상세에는 "도전 기록 있음"이 보여서 작성 화면이 그 칸을 잠근다. 다른 사람에게는 false
        mockMvc.perform(get("/api/routines/{id}", routineId).header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.hasTrials").value(true));
        mockMvc.perform(get("/api/routines/{id}", routineId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.hasTrials").value(false));

        updateRoutine(routineId, simple("7일 루틴", 8))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("다른 사람의 도전 기록이 있는 루틴은 분야·기간·기간 방식(일수·요일)을 바꿀 수 없습니다. "
                        + "이름·설명·사이클·할 일은 고칠 수 있습니다."));
        updateRoutine(routineId, with(simple("7일 루틴", 7), "category", "WORKOUT"))
                .andExpect(status().isConflict());
        updateRoutine(routineId, with(simple("7일 루틴", 7), "scheduleType", "WEEK"))
                .andExpect(status().isConflict());
        updateRoutine(routineId, with(routine("새 제목", "STUDY", 45, everyday(7)), "cycleDays", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("새 제목"))
                .andExpect(jsonPath("$.cycleDays").value(1))
                .andExpect(jsonPath("$.dailyMinutes").value(45));
    }

    @Test
    @DisplayName("정상: 도전 기록이 있는 루틴 삭제 → 204, 행은 DELETED로 남고 상세·목록·새 시작에서 사라짐 → 진행 중 도전은 계속 체크·완료 가능")
    void deleteRoutineWithTrialsKeepsRow() throws Exception {
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        long trialId = startTrial(mina, routineId, today());

        mockMvc.perform(delete("/api/routines/{id}", routineId).header(AUTHORIZATION, bearer(tae)))
                .andExpect(status().isNoContent());

        assertThat(dbString("SELECT status FROM routines WHERE id = ?", routineId)).isEqualTo("DELETED");
        assertThat(dbInt("SELECT COUNT(*) FROM routine_items WHERE routine_id = ?", routineId)).isEqualTo(3);
        mockMvc.perform(get("/api/routines/{id}", routineId)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/routines")).andExpect(jsonPath("$.items", hasSize(0)));
        mockMvc.perform(get("/api/me/routines").header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$", hasSize(0)));
        startTrialRequest(junho, routineId, today()).andExpect(status().isNotFound());

        doDay(mina, trialId, 1);
        mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.trial.routineTitle").value("3일 루틴"))
                .andExpect(jsonPath("$.trial.doneDays").value(1));
    }

    // ───────────── 도우미 ─────────────

    private ResultActions check(String token, long trialId, long itemId, boolean checked) throws Exception {
        return mockMvc.perform(patch("/api/trials/{id}/items/{itemId}", trialId, itemId)
                .header(AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("checked", checked)));
    }

    private ResultActions complete(String token, long trialId, int dayNo) throws Exception {
        return mockMvc.perform(post("/api/trials/{id}/days/{dayNo}/complete", trialId, dayNo)
                .header(AUTHORIZATION, bearer(token)));
    }

    private ResultActions quit(String token, long trialId) throws Exception {
        return mockMvc.perform(post("/api/trials/{id}/quit", trialId).header(AUTHORIZATION, bearer(token)));
    }

    private ResultActions updateRoutine(long routineId, Map<String, Object> body) throws Exception {
        return mockMvc.perform(put("/api/routines/{id}", routineId)
                .header(AUTHORIZATION, bearer(tae))
                .contentType(MediaType.APPLICATION_JSON)
                .content(toJson(body)));
    }

    /** 상세에서 n일차 할 일 번호들 */
    private List<Long> itemIds(String token, long trialId, int dayNo) throws Exception {
        String detail = body(mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk()));
        List<Number> ids = JsonPath.read(detail, "$.days[" + (dayNo - 1) + "].items[*].id");
        return ids.stream().map(Number::longValue).toList();
    }

    /** n일차 할 일을 모두 체크 */
    private void checkAll(String token, long trialId, int dayNo) throws Exception {
        for (long itemId : itemIds(token, trialId, dayNo)) {
            check(token, trialId, itemId, true).andExpect(status().isOk());
        }
    }

    /** n일차를 모두 체크하고 완료 */
    private void doDay(String token, long trialId, int dayNo) throws Exception {
        checkAll(token, trialId, dayNo);
        complete(token, trialId, dayNo).andExpect(status().isOk());
    }

    /** 하루 뒤로. 로그인 토큰은 120분이면 만료되므로 세 사람 모두 다시 로그인한다 */
    private void nextDay() throws Exception {
        clock.advance(Duration.ofDays(1));
        tae = loginToken("tae@example.com");
        mina = loginToken("mina@example.com");
        junho = loginToken("junho@example.com");
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private int dbInt(String sql, Object arg) {
        Integer value = arg == null
                ? jdbcTemplate.queryForObject(sql, Integer.class)
                : jdbcTemplate.queryForObject(sql, Integer.class, arg);
        return value == null ? 0 : value;
    }

    private String dbString(String sql, Object arg) {
        return jdbcTemplate.queryForObject(sql, String.class, arg);
    }
}
