package kr.ac.jbnu.ath.webserviceproject202117321.stats;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.day;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.restDay;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.routine;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.simple;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import kr.ac.jbnu.ath.webserviceproject202117321.support.StatsFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

/**
 * 통계·검증 배지·일차별 달성률·칭호·인기 목록 테스트 (M3-3).
 * 끝난 도전 10건·20건 같은 기록은 API로 만들기에 너무 길어서 StatsFixtures로 DB에 바로 넣고, 결과는 API로 확인한다.
 * 테스트 시계의 오늘은 2026-12-07(월) 09:00.
 */
@DisplayName("통계·칭호·인기 목록")
class StatsApiTest extends ApiTestSupport {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private StatsFixtures fx;
    private String tae; // 루틴 작성자
    private long taeId;
    private int userSeq;

    @BeforeEach
    void setUp() throws Exception {
        fx = new StatsFixtures(jdbcTemplate);
        tae = signupAndLogin("tae@example.com", "태형");
        taeId = userId("tae@example.com");
    }

    // ───────────── 완주율·달성률·검증 배지 ─────────────

    @Test
    @DisplayName("완주율·달성률: 끝난 도전 4건이면 건수만(% 없음) → 5건째(중도 포기, 10일 중 3일)부터 완주율 80%·달성률 86% 표시")
    void ratesShownFromFiveEnded() throws Exception {
        long routineId = createRoutine(tae, simple("10일 루틴", 10));
        for (int i = 0; i < 4; i++) {
            fx.ended(newUser(), routineId, taeId, true, 10, 10);
        }
        routineDetail(routineId)
                .andExpect(jsonPath("$.stats.endedCount").value(4))
                .andExpect(jsonPath("$.stats.completedCount").value(4))
                .andExpect(jsonPath("$.stats.completionRate").doesNotExist())
                .andExpect(jsonPath("$.stats.achievementRate").doesNotExist());

        fx.ended(newUser(), routineId, taeId, false, 10, 3);
        routineDetail(routineId)
                .andExpect(jsonPath("$.stats.endedCount").value(5))
                .andExpect(jsonPath("$.stats.completedCount").value(4))
                .andExpect(jsonPath("$.stats.completionRate").value(80))   // 4 / 5
                .andExpect(jsonPath("$.stats.achievementRate").value(86))  // (40 + 3) / 50
                .andExpect(jsonPath("$.stats.verified").value(false));
    }

    @Test
    @DisplayName("세는 기준: 사람마다 최근 1건만·취소와 체험·내 루틴 하기는 빼고·날짜가 지난 진행 중 도전은 완주로 셈 → 끝난 5건·완주율 100%·달성률 96%, 진행 중 2건(예정 포함)")
    void whichTrialsCount() throws Exception {
        long routineId = createRoutine(tae, simple("10일 루틴", 10));
        long again = newUser();
        fx.ended(again, routineId, taeId, false, 10, 1); // 예전에 중도 포기 (최근 도전이 아니라서 안 셈)
        fx.ended(again, routineId, taeId, true, 10, 10); // 다시 해서 완주 (이 사람의 최근 1건)
        fx.trial(newUser(), routineId, taeId, "FULL", "CANCELED", today().plusDays(1), 10, 10, 0,
                LocalDateTime.of(2026, 12, 6, 12, 0));
        fx.trial(newUser(), routineId, taeId, "TASTE", "COMPLETED", LocalDate.of(2026, 11, 1), 3, 3, 3,
                LocalDateTime.of(2026, 11, 4, 0, 0));
        fx.trial(newUser(), routineId, taeId, "FULL", "ACTIVE", today().minusDays(2), 10, 10, 2, null); // 진행 중
        fx.trial(newUser(), routineId, taeId, "FULL", "ACTIVE", today().plusDays(3), 10, 10, 0, null);  // 시작 전(예정)
        // DB는 아직 ACTIVE지만 마지막 일차(11/29)가 지난 도전 → 완주로 셈
        fx.trial(newUser(), routineId, taeId, "FULL", "ACTIVE", LocalDate.of(2026, 11, 20), 10, 10, 8, null);
        for (int i = 0; i < 3; i++) {
            fx.ended(newUser(), routineId, taeId, true, 10, 10);
        }
        // 작성자가 자기 루틴을 한 도전(내 루틴 하기): 끝난 것도 진행 중인 것도 세지 않는다 (12-5)
        fx.ended(taeId, routineId, taeId, true, 10, 10);
        fx.trial(taeId, routineId, taeId, "FULL", "ACTIVE", today(), 10, 10, 0, null);

        routineDetail(routineId)
                .andExpect(jsonPath("$.stats.endedCount").value(5))
                .andExpect(jsonPath("$.stats.completedCount").value(5))
                .andExpect(jsonPath("$.stats.completionRate").value(100))
                .andExpect(jsonPath("$.stats.achievementRate").value(96)) // (10 + 8 + 30) / 50
                .andExpect(jsonPath("$.stats.activeCount").value(2));
    }

    @Test
    @DisplayName("검증 배지: 끝난 9건이면 없음 → 10건·완주율 70%·달성률 70%(경계값)면 붙음 → 한 건의 완료 일차가 줄어 달성률 69%가 되면 다시 없음")
    void verifiedBadgeBoundary() throws Exception {
        long routineId = createRoutine(tae, simple("10일 루틴", 10));
        for (int i = 0; i < 7; i++) {
            fx.ended(newUser(), routineId, taeId, true, 10, 7);
        }
        for (int i = 0; i < 2; i++) {
            fx.ended(newUser(), routineId, taeId, false, 10, 7);
        }
        routineDetail(routineId)
                .andExpect(jsonPath("$.stats.endedCount").value(9))
                .andExpect(jsonPath("$.stats.verified").value(false));

        long last = fx.ended(newUser(), routineId, taeId, false, 10, 7);
        routineDetail(routineId)
                .andExpect(jsonPath("$.stats.endedCount").value(10))
                .andExpect(jsonPath("$.stats.completionRate").value(70))  // 7 / 10
                .andExpect(jsonPath("$.stats.achievementRate").value(70)) // 70 / 100
                .andExpect(jsonPath("$.stats.verified").value(true));

        jdbcTemplate.update("UPDATE trials SET done_days = 6 WHERE id = ?", last);
        routineDetail(routineId)
                .andExpect(jsonPath("$.stats.achievementRate").value(69))
                .andExpect(jsonPath("$.stats.verified").value(false));
    }

    // ───────────── 일차별 달성률·고비 일차 ─────────────

    @Test
    @DisplayName("일차별 달성률: 쉬는 날 없음·오늘 일차 포함·포기한 날까지 포함·사람마다 최근 1건·취소와 체험 제외 → 1일차 7명 중 5명 71%, 3일차 6명 중 2명 33%(고비 일차), 4일차 3명 중 1명(% 없음)")
    void dayStatsAndHardestDay() throws Exception {
        // 1일차 할 일, 2일차 쉬는 날, 3·4일차 할 일
        long routineId = createRoutine(tae, routine("4일 루틴", "STUDY", 30,
                List.of(day("1일차"), restDay(), day("3일차"), day("4일차"))));
        String mina = signupAndLogin("mina@example.com", "민아");
        long minaId = userId("mina@example.com");
        LocalDate dec4 = LocalDate.of(2026, 12, 4);
        LocalDate dec5 = LocalDate.of(2026, 12, 5);

        // A조: 12/4 시작 → 1일차 12/4, 3일차 12/6, 4일차 12/7(오늘)
        withDays(fx.trial(newUser(), routineId, taeId, "FULL", "COMPLETED", dec4, 4, 3, 3,
                LocalDateTime.of(2026, 12, 7, 8, 0)), dec4, true, true, true);
        withDays(activeTrial(newUser(), routineId, dec4, 1), dec4, true, false, false);
        withDays(activeTrial(newUser(), routineId, dec4, 1), dec4, true, false, false);
        // B조: 12/5 시작 → 1일차 12/5, 3일차 12/7(오늘), 4일차 12/8(아직 안 옴). 민아는 오늘 3일차를 완료함
        long minaTrial = activeTrial(minaId, routineId, dec5, 2);
        withDays(minaTrial, dec5, true, true, false);
        withDays(activeTrial(newUser(), routineId, dec5, 1), dec5, true, false, false);
        // 12/4 시작, 12/6(3일차 날) 10시에 중도 포기 → 1·3일차는 맞은 것으로, 4일차(12/7)는 맞지 않은 것으로 셈
        withDays(fx.trial(newUser(), routineId, taeId, "FULL", "QUIT", dec4, 4, 3, 0,
                LocalDateTime.of(2026, 12, 6, 10, 0)), dec4, false, false, false);
        // 예전에 완주하고 오늘 다시 시작한 사람 → 최근 도전(오늘 1일차, 아직 미완료)만 셈
        long again = newUser();
        withDays(fx.trial(again, routineId, taeId, "FULL", "COMPLETED", LocalDate.of(2026, 11, 1), 4, 3, 3,
                LocalDateTime.of(2026, 11, 5, 0, 0)), LocalDate.of(2026, 11, 1), true, true, true);
        withDays(activeTrial(again, routineId, today(), 0), today(), false, false, false);
        // 세지 않는 것: 시작 전에 취소한 도전, 체험
        withDays(fx.trial(newUser(), routineId, taeId, "FULL", "CANCELED", dec4, 4, 3, 0,
                LocalDateTime.of(2026, 12, 3, 12, 0)), dec4, false, false, false);
        long taste = fx.trial(newUser(), routineId, taeId, "TASTE", "COMPLETED", dec4, 3, 2, 2,
                LocalDateTime.of(2026, 12, 7, 0, 0));
        fx.day(taste, 1, dec4, true);
        fx.day(taste, 3, dec4.plusDays(2), true);

        routineDetail(routineId)
                .andExpect(jsonPath("$.dayStats", hasSize(3))) // 쉬는 날(2일차)은 없음
                .andExpect(jsonPath("$.dayStats[0].dayNo").value(1))
                .andExpect(jsonPath("$.dayStats[0].reached").value(7))
                .andExpect(jsonPath("$.dayStats[0].done").value(5))
                .andExpect(jsonPath("$.dayStats[0].rate").value(71))
                .andExpect(jsonPath("$.dayStats[1].dayNo").value(3))
                .andExpect(jsonPath("$.dayStats[1].reached").value(6))
                .andExpect(jsonPath("$.dayStats[1].done").value(2))
                .andExpect(jsonPath("$.dayStats[1].rate").value(33))
                .andExpect(jsonPath("$.dayStats[2].dayNo").value(4))
                .andExpect(jsonPath("$.dayStats[2].reached").value(3))
                .andExpect(jsonPath("$.dayStats[2].done").value(1))
                .andExpect(jsonPath("$.dayStats[2].rate").doesNotExist()) // 5명 미만
                .andExpect(jsonPath("$.hardestDay.dayNo").value(3))
                .andExpect(jsonPath("$.hardestDay.rate").value(33));

        // 민아의 도전 상세: 오늘은 3일차, 전체 "6명 중 2명, 33%"
        mockMvc.perform(get("/api/trials/{id}", minaTrial).header(AUTHORIZATION, bearer(mina)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trial.todayDayNo").value(3))
                .andExpect(jsonPath("$.todayStat.dayNo").value(3))
                .andExpect(jsonPath("$.todayStat.reached").value(6))
                .andExpect(jsonPath("$.todayStat.done").value(2))
                .andExpect(jsonPath("$.todayStat.rate").value(33));
    }

    // ───────────── 칭호 ─────────────

    @Test
    @DisplayName("칭호: 7일 이상 루틴을 달성률 80% 이상으로 완주한 서로 다른 루틴 2개(같은 루틴 두 번·6일 루틴·70%·체험·내 루틴 하기는 안 셈) → '새싹', 내 정보·로그인·작성자 칭호에 표시")
    void titleCountsDistinctQualifiedRoutines() throws Exception {
        String mina = signupAndLogin("mina@example.com", "민아");
        long minaId = userId("mina@example.com");
        mockMvc.perform(get("/api/auth/me").header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.title").doesNotExist());
        // 내 루틴 하기는 100%로 완주해도 칭호에 안 셈 → 혼자 만들고 혼자 채워 칭호를 얻을 수 없다 (12-5)
        long minaOwn = createRoutine(mina, simple("민아의 7일 루틴", 7));
        fx.ended(minaId, minaOwn, minaId, true, 7, 7);
        mockMvc.perform(get("/api/auth/me").header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.title").doesNotExist());

        long seven = createRoutine(tae, simple("7일 루틴", 7));
        long six = createRoutine(tae, simple("6일 루틴", 6));
        long tenC = createRoutine(tae, simple("10일 루틴 C", 10));
        long tenD = createRoutine(tae, simple("10일 루틴 D", 10));
        fx.ended(minaId, seven, taeId, true, 7, 6);  // 85% → 셈
        fx.ended(minaId, seven, taeId, true, 7, 7);  // 같은 루틴을 다시 완주 → 1개로
        fx.ended(minaId, six, taeId, true, 6, 6);    // 6일 루틴 → 안 셈
        fx.ended(minaId, tenC, taeId, true, 10, 8);  // 80% 경계값 → 셈
        fx.ended(minaId, tenD, taeId, true, 10, 7);  // 70% → 안 셈
        fx.trial(minaId, tenD, taeId, "TASTE", "COMPLETED", LocalDate.of(2026, 11, 1), 7, 7, 7,
                LocalDateTime.of(2026, 11, 8, 0, 0)); // 체험 → 안 셈

        mockMvc.perform(get("/api/auth/me").header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.title").value("새싹"));
        login("mina@example.com", PASSWORD)
                .andExpect(jsonPath("$.user.title").value("새싹"));

        long minaRoutine = createRoutine(mina, simple("민아의 루틴", 3));
        routineDetail(minaRoutine)
                .andExpect(jsonPath("$.owner.nickname").value("민아"))
                .andExpect(jsonPath("$.owner.title").value("새싹"));
        routineDetail(seven)
                .andExpect(jsonPath("$.owner.title").doesNotExist()); // 태형은 칭호 없음
    }

    // ───────────── 인기 목록 ─────────────

    @Test
    @DisplayName("이번 주 인기: 최근 7일 하트 수 순(8일 전 하트는 빠짐) / 누적 인기: 전체 하트 수 순")
    void weeklyAndTotalSort() throws Exception {
        long r1 = createRoutine(tae, simple("루틴1", 3));
        long r2 = createRoutine(tae, simple("루틴2", 3));
        long r3 = createRoutine(tae, simple("루틴3", 3));
        LocalDateTime now = LocalDateTime.now(clock);
        for (int i = 0; i < 3; i++) {
            heart(r1, now.minusDays(8)); // 지난주 하트 3개
        }
        heart(r1, now.minusHours(1));    // 이번 주 1개 → 누적 4, 이번 주 1
        heart(r2, now.minusDays(6));
        heart(r2, now.minusDays(6));     // 이번 주 2개 → 누적 2, 이번 주 2

        assertThat(listIds("weekly")).containsExactly(r2, r1, r3);
        list("weekly")
                .andExpect(jsonPath("$.items[0].stats.weeklyHeartCount").value(2))
                .andExpect(jsonPath("$.items[1].stats.weeklyHeartCount").value(1));
        assertThat(listIds("total")).containsExactly(r1, r2, r3);
        list("total").andExpect(jsonPath("$.items[0].heartCount").value(4));
    }

    @Test
    @DisplayName("인기 순 동점 처리: 하트 수가 같으면 검증된 루틴(80%) → %로 보이는 루틴 중 보이는 달성률 높은 순(100% → 90%, 90.9%와 90.0%는 둘 다 90%라 새 루틴 먼저) → 끝난 도전 4건이라 % 없는 루틴 → 기록 없는 루틴, verified=true면 검증된 루틴만")
    void popularTieBreak() throws Exception {
        long verified = createRoutine(tae, simple("검증된 루틴", 10)); // 가장 먼저 올림
        long ninetyPoint9 = createRoutine(tae, simple("90.9% 루틴", 11));
        long ninety = createRoutine(tae, simple("90% 루틴", 10));
        long hundred = createRoutine(tae, simple("100% 루틴", 10));
        long noRecord = createRoutine(tae, simple("기록 없는 루틴", 10));
        long fourOnly = createRoutine(tae, simple("4건 루틴", 10)); // 가장 나중에 올림
        for (int i = 0; i < 10; i++) {
            long user = newUser();
            fx.ended(user, verified, taeId, true, 10, 8);
            if (i < 5) {
                fx.ended(user, ninetyPoint9, taeId, true, 11, 10); // 50 / 55 = 90.9…% → 보이는 % 90
                fx.ended(user, ninety, taeId, true, 10, 9);        // 45 / 50 = 90%
                fx.ended(user, hundred, taeId, true, 10, 10);
            }
            if (i < 4) {
                fx.ended(user, fourOnly, taeId, true, 10, 10);
            }
        }

        List<Long> popular = List.of(verified, hundred, ninety, ninetyPoint9, fourOnly, noRecord);
        assertThat(listIds("total")).containsExactlyElementsOf(popular);
        assertThat(listIds("weekly")).containsExactlyElementsOf(popular);
        assertThat(listIds("new")).containsExactly(fourOnly, noRecord, hundred, ninety, ninetyPoint9, verified);
        mockMvc.perform(get("/api/routines").param("sort", "total").param("verified", "true"))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(verified))
                .andExpect(jsonPath("$.items[0].stats.verified").value(true))
                .andExpect(jsonPath("$.items[0].stats.achievementRate").value(80));
    }

    // ───────────── 작성자 기록 ─────────────

    @Test
    @DisplayName("검증된 작성자: 자기 루틴들을 합쳐 끝난 도전 19건이면 아님 → 20건·완주율·달성률 70% 이상이면 verified, 루틴을 삭제(비활성화)해도 기록은 그대로")
    void verifiedAuthor() throws Exception {
        long a = createRoutine(tae, simple("루틴A", 10));
        long b = createRoutine(tae, simple("루틴B", 10));
        for (int i = 0; i < 10; i++) {
            long user = newUser();
            fx.ended(user, a, taeId, true, 10, 10);
            if (i < 9) {
                fx.ended(user, b, taeId, true, 10, 8);
            }
        }
        userPage(taeId)
                .andExpect(jsonPath("$.user.nickname").value("태형"))
                .andExpect(jsonPath("$.user.verified").value(false))
                .andExpect(jsonPath("$.record.endedCount").value(19))
                .andExpect(jsonPath("$.record.completionRate").value(100))
                .andExpect(jsonPath("$.record.achievementRate").value(90)) // (100 + 72) / 190 = 90.5 → 내림
                .andExpect(jsonPath("$.routines", hasSize(2)));

        fx.ended(newUser(), b, taeId, true, 10, 8);
        userPage(taeId)
                .andExpect(jsonPath("$.user.verified").value(true))
                .andExpect(jsonPath("$.record.endedCount").value(20))
                .andExpect(jsonPath("$.record.verified").value(true));
        list("new").andExpect(jsonPath("$.items[0].owner.verified").value(true));

        mockMvc.perform(delete("/api/routines/{id}", b).header(AUTHORIZATION, bearer(tae)))
                .andExpect(status().isNoContent());
        userPage(taeId)
                .andExpect(jsonPath("$.routines", hasSize(1)))       // 삭제한 루틴은 목록에서 빠지고
                .andExpect(jsonPath("$.record.endedCount").value(20)) // 기록은 남는다
                .andExpect(jsonPath("$.user.verified").value(true));
    }

    // ───────────── 도우미 ─────────────

    private long newUser() {
        userSeq++;
        return fx.user("사용자" + userSeq);
    }

    private long userId(String email) {
        return userRepository.findByEmail(email).orElseThrow().getId();
    }

    /** 진행 중인 FULL 도전 (4일 루틴, 할 일 있는 일차 3개) */
    private long activeTrial(long userId, long routineId, LocalDate start, int doneDays) {
        return fx.trial(userId, routineId, taeId, "FULL", "ACTIVE", start, 4, 3, doneDays, null);
    }

    /** 4일 루틴의 일차 기록 3행(1·3·4일차, 2일차는 쉬는 날이라 행 없음) */
    private void withDays(long trialId, LocalDate start, boolean day1, boolean day3, boolean day4) {
        fx.day(trialId, 1, start, day1);
        fx.day(trialId, 3, start.plusDays(2), day3);
        fx.day(trialId, 4, start.plusDays(3), day4);
    }

    /** 다른 사람이 완주(3일 중 3일)하고 그 시각에 하트를 준 기록 */
    private void heart(long routineId, LocalDateTime at) {
        long user = newUser();
        long trialId = fx.ended(user, routineId, taeId, true, 3, 3);
        fx.heart(trialId, user, routineId, at);
    }

    private ResultActions routineDetail(long routineId) throws Exception {
        return mockMvc.perform(get("/api/routines/{id}", routineId)).andExpect(status().isOk());
    }

    private ResultActions userPage(long userId) throws Exception {
        return mockMvc.perform(get("/api/users/{userId}/routines", userId)).andExpect(status().isOk());
    }

    private ResultActions list(String sort) throws Exception {
        return mockMvc.perform(get("/api/routines").param("sort", sort)).andExpect(status().isOk());
    }

    private List<Long> listIds(String sort) throws Exception {
        List<Number> ids = JsonPath.read(body(list(sort)), "$.items[*].id");
        return ids.stream().map(Number::longValue).toList();
    }
}
