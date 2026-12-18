package kr.ac.jbnu.ath.webserviceproject202117321.routine;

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
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

/**
 * 루틴 등록·조회·수정·삭제·공개 전환 API 테스트 (M3-1).
 * 테스트 이름은 "검증 상황: 준비 → 동작 → 예상 결과" 순서 (보고서 04장 표의 재료).
 */
@DisplayName("루틴 API")
class RoutineApiTest extends ApiTestSupport {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String tae;   // 작성자
    private String mina;  // 다른 사용자

    @BeforeEach
    void users() throws Exception {
        tae = signupAndLogin("tae@example.com", "태형");
        mina = signupAndLogin("mina@example.com", "민아");
    }

    // ───────────── 등록·상세 ─────────────

    @Test
    @DisplayName("정상: 쉬는 날·걸리는 시간이 있는 3일 루틴 등록 → 201, 상세에서 일차별 할 일·쉬는 날·시간이 그대로 보이고, "
            + "하루 시간은 할 일 있는 날 합(50분·125분)의 평균 올림 88분, 할 일 3줄 저장")
    void createAndReadDetail() throws Exception {
        Map<String, Object> body = routineOf("토익 3일 체험", "STUDY", List.of(
                dayOf(item("단어 50개", 30), item("듣기 1회", 20)),
                restDay(),
                dayOf(item("모의고사 1회", 125))));

        ResultActions created = mockMvc.perform(post("/api/routines")
                        .header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("토익 3일 체험"))
                .andExpect(jsonPath("$.goal").doesNotExist())
                .andExpect(jsonPath("$.category").value("STUDY"))
                .andExpect(jsonPath("$.categoryLabel").value("공부"))
                .andExpect(jsonPath("$.scheduleType").value("DAYS"))
                .andExpect(jsonPath("$.durationDays").value(3))
                .andExpect(jsonPath("$.cycleDays").value(3))
                .andExpect(jsonPath("$.restDays").value(1))
                .andExpect(jsonPath("$.dailyMinutes").value(88))
                .andExpect(jsonPath("$.status").value("PUBLIC"))
                .andExpect(jsonPath("$.mine").value(true))
                .andExpect(jsonPath("$.hasTrials").value(false))
                .andExpect(jsonPath("$.owner.nickname").value("태형"))
                .andExpect(jsonPath("$.owner.email").doesNotExist());
        long id = ((Number) JsonPath.read(body(created), "$.id")).longValue();

        // 비로그인으로 상세 조회
        mockMvc.perform(get("/api/routines/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mine").value(false))
                .andExpect(jsonPath("$.days", hasSize(3)))
                .andExpect(jsonPath("$.days[0].dayNo").value(1))
                .andExpect(jsonPath("$.days[0].rest").value(false))
                .andExpect(jsonPath("$.days[0].items[0].content").value("단어 50개"))
                .andExpect(jsonPath("$.days[0].items[0].minutes").value(30))
                .andExpect(jsonPath("$.days[0].items[1].minutes").value(20))
                .andExpect(jsonPath("$.days[0].items[0].startTime").doesNotExist())
                .andExpect(jsonPath("$.days[1].rest").value(true))
                .andExpect(jsonPath("$.days[1].items", hasSize(0)))
                .andExpect(jsonPath("$.days[2].items[0].content").value("모의고사 1회"))
                .andExpect(jsonPath("$.createdAt").value("2026-12-07T09:00:00"));

        assertThat(itemCount(id)).isEqualTo(3);
    }

    @Test
    @DisplayName("정상(걸리는 시간 선택): 시간을 안 적은 할 일 → 201, minutes null / 일부만 적으면 적은 시간만 더해 평균(10분 ÷ 2일 → 5분) "
            + "/ 하나도 안 적으면 하루 시간 null → 목록의 하루 시간 거르기에서 빠지고 다른 거르기에는 나옴")
    void minutesAreOptional() throws Exception {
        // 1일차: 시간 있는 할 일 + 시간 없는 할 일, 2일차: 시간 없는 할 일만
        long partly = createRoutine(tae, routineOf("물 마시고 스트레칭", "LIFESTYLE", List.of(
                dayOf(item("스트레칭", 10), item("물 2L 마시기", null)),
                dayOf(item("물 2L 마시기", null)))));
        mockMvc.perform(get("/api/routines/{id}", partly))
                .andExpect(jsonPath("$.dailyMinutes").value(5))
                .andExpect(jsonPath("$.days[0].items[0].minutes").value(10))
                .andExpect(jsonPath("$.days[0].items[1].minutes").doesNotExist())
                .andExpect(jsonPath("$.days[1].items[0].content").value("물 2L 마시기"));

        long untimed = createRoutine(tae, routineOf("감사 일기", "MIND", List.of(
                dayOf(item("감사 일기 3줄", null)),
                dayOf(item("감사 일기 3줄", null)))));
        mockMvc.perform(get("/api/routines/{id}", untimed))
                .andExpect(jsonPath("$.dailyMinutes").doesNotExist());
        mockMvc.perform(get("/api/routines").param("sort", "new"))
                .andExpect(jsonPath("$.items[0].title").value("감사 일기"))
                .andExpect(jsonPath("$.items[0].dailyMinutes").doesNotExist());

        listTitles("maxMinutes", "60").andExpect(jsonPath("$.items[*].title")
                .value(org.hamcrest.Matchers.contains("물 마시고 스트레칭")));
        listTitles("category", "MIND").andExpect(jsonPath("$.items[*].title")
                .value(org.hamcrest.Matchers.contains("감사 일기")));
    }

    @Test
    @DisplayName("정상: 요일 루틴(2주, 월~토 할 일·일요일 쉼) 등록 → 201, 마지막 일차(일요일)가 쉬는 날이어도 저장, 기간 방식 WEEK·사이클 7일")
    void createWeekRoutineEndingWithRest() throws Exception {
        long id = createRoutine(tae, weekRoutine("주 6일 홈트", "WORKOUT", 2));

        mockMvc.perform(get("/api/routines/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scheduleType").value("WEEK"))
                .andExpect(jsonPath("$.durationDays").value(14))
                .andExpect(jsonPath("$.cycleDays").value(7))
                .andExpect(jsonPath("$.restDays").value(2))
                .andExpect(jsonPath("$.days[13].rest").value(true))
                .andExpect(jsonPath("$.dailyMinutes").value(10));
        mockMvc.perform(get("/api/routines"))
                .andExpect(jsonPath("$.items[0].scheduleType").value("WEEK"));
        assertThat(itemCount(id)).isEqualTo(12);
    }

    @Test
    @DisplayName("정상(최대 크기): 365일 × 하루 15개 루틴 등록 → 201, 할 일 5,475줄이 한 번에 저장")
    void createLargestRoutine() throws Exception {
        List<Map<String, Object>> days = new ArrayList<>();
        String[] fifteen = new String[15];
        for (int i = 0; i < 15; i++) {
            fifteen[i] = "할 일 " + (i + 1);
        }
        for (int d = 0; d < 365; d++) {
            days.add(day(fifteen));
        }

        long id = createRoutine(tae, routine("1년 루틴", "WORKOUT", 90, days));

        assertThat(itemCount(id)).isEqualTo(365 * 15);
        mockMvc.perform(get("/api/routines/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days", hasSize(365)))
                .andExpect(jsonPath("$.days[364].items", hasSize(15)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidRoutines")
    @DisplayName("입력 오류: 규칙에 맞지 않는 루틴 등록 → 400 VALIDATION_FAILED와 틀린 곳 안내, 루틴 0건")
    void createInvalid(String situation, Map<String, Object> body, String expectedMessage) throws Exception {
        mockMvc.perform(post("/api/routines")
                        .header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(containsString(expectedMessage)));

        assertThat(routineCount()).isZero();
        assertThat(totalItemCount()).isZero();
    }

    static Stream<Arguments> invalidRoutines() {
        Map<String, Object> ok = simple("정상 루틴", 3);
        List<Map<String, Object>> sixteen = new ArrayList<>(Collections.nCopies(3, day("할 일")));
        String[] items16 = new String[16];
        java.util.Arrays.fill(items16, "할 일");
        sixteen.set(1, day(items16));

        Map<String, Object> week = weekRoutine("요일 루틴", "WORKOUT", 2);

        return Stream.of(
                arguments("기간 366일", with(simple("긴 루틴", 3), "durationDays", 366), "기간은 1~365일"),
                arguments("기간 3일인데 2일치만 보냄", with(ok, "days", everyday(2)), "일차 수(2개)가 기간(3일)과 같아야"),
                arguments("1일차를 쉬는 날로", with(ok, "days", List.of(restDay(), day("a"), day("b"))),
                        "1일차는 쉬는 날로 정할 수 없습니다"),
                arguments("기간 방식 없음", with(ok, "scheduleType", null), "일수로 정할지 요일로 정할지"),
                arguments("사이클 32일", with(simple("긴 루틴", 40), "cycleDays", 32), "사이클은 1~31일"),
                arguments("사이클(4일)이 기간(3일)보다 김", with(ok, "cycleDays", 4), "사이클(4일)은 기간(3일)보다 길 수 없습니다"),
                arguments("요일 루틴인데 기간 10일(7의 배수 아님)",
                        with(with(simple("열흘", 10), "scheduleType", "WEEK"), "cycleDays", 7), "요일 루틴은 기간을 주 단위"),
                arguments("요일 루틴인데 사이클 5일", with(week, "cycleDays", 5), "요일 루틴은 기간을 주 단위"),
                arguments("쉬는 날이 아닌데 할 일 0개",
                        with(ok, "days", List.of(day("a"), Map.of("rest", false, "items", List.of()), day("b"))),
                        "2일차: 할 일을 1개 이상"),
                arguments("쉬는 날에 할 일을 넣음",
                        with(ok, "days", List.of(day("a"), Map.of("rest", true, "items", List.of(Map.of("content", "x"))),
                                day("b"))),
                        "2일차: 쉬는 날에는 할 일을 넣을 수 없습니다"),
                arguments("하루 할 일 16개", with(ok, "days", sixteen), "2일차: 할 일은 하루 15개까지"),
                arguments("할 일 내용 61자", with(ok, "days", List.of(day("가".repeat(61)), day("a"), day("b"))),
                        "1일차 1번째 할 일: 내용을 1~60자"),
                // 걸리는 시간은 선택이라 비워 두면 저장된다 (12-5). 적었다면 1~600분
                arguments("걸리는 시간 0분", with(ok, "days", List.of(dayOf(item("a", 0)), day("b"), day("c"))),
                        "1일차 1번째 할 일: 걸리는 시간은 1~600분으로 적어 주세요. (모르면 비워 둬도 돼요)"),
                arguments("걸리는 시간 601분", with(ok, "days", List.of(day("a"), day("b"), dayOf(item("c", 601)))),
                        "3일차 1번째 할 일: 걸리는 시간은 1~600분으로"),
                arguments("하루 할 일 시간 합 1441분",
                        with(ok, "days", List.of(day("a"), dayOf(item("b", 600), item("c", 600), item("d", 241)), day("e"))),
                        "2일차: 할 일 시간을 모두 더하면 1441분이라 하루(1440분)를 넘습니다"),
                arguments("이름 빈칸", with(ok, "title", "  "), "루틴 이름을 적어"),
                arguments("분야 없음", with(ok, "category", null), "분야를 골라")
        );
    }

    @Test
    @DisplayName("입력 오류: 없는 분야(SLEEP)로 등록 → 400 BAD_INPUT, 루틴 0건")
    void createWithUnknownCategory() throws Exception {
        mockMvc.perform(post("/api/routines")
                        .header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(with(simple("수면", 3), "category", "SLEEP"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_INPUT"));
        assertThat(routineCount()).isZero();
    }

    // ───────────── 인증·권한 ─────────────

    @Test
    @DisplayName("인증 위반: 토큰 없이 루틴 등록 → 401 TOKEN_REQUIRED, 루틴 0건")
    void createWithoutToken() throws Exception {
        mockMvc.perform(post("/api/routines")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(simple("몰래 등록", 3))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REQUIRED"));
        assertThat(routineCount()).isZero();
    }

    @Test
    @DisplayName("권한 위반: 남의 루틴 수정·공개 전환·삭제 → 모두 403 FORBIDDEN, 루틴과 할 일은 그대로")
    void othersCannotModify() throws Exception {
        long id = createRoutine(tae, simple("태형의 루틴", 3));

        mockMvc.perform(put("/api/routines/{id}", id)
                        .header(AUTHORIZATION, bearer(mina))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(simple("민아가 바꾼 제목", 5))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(patch("/api/routines/{id}/visibility", id)
                        .header(AUTHORIZATION, bearer(mina))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("visibility", "PRIVATE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/routines/{id}", id).header(AUTHORIZATION, bearer(mina)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/routines/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("태형의 루틴"))
                .andExpect(jsonPath("$.status").value("PUBLIC"))
                .andExpect(jsonPath("$.durationDays").value(3));
        assertThat(itemCount(id)).isEqualTo(3);
    }

    // ───────────── 공개·비공개 ─────────────

    @Test
    @DisplayName("정상: 비공개로 바꾸면 목록·사용자별 루틴·남의 상세에서 사라지고(404) 작성자에게만 보임 → 다시 공개하면 목록에 나옴")
    void privateRoutineIsHidden() throws Exception {
        long id = createRoutine(tae, simple("비공개 될 루틴", 3));
        long taeId = userRepository.findByEmail("tae@example.com").orElseThrow().getId();

        changeVisibility(tae, id, "PRIVATE").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRIVATE"));

        mockMvc.perform(get("/api/routines")).andExpect(jsonPath("$.items", hasSize(0)));
        mockMvc.perform(get("/api/users/{userId}/routines", taeId)).andExpect(jsonPath("$.routines", hasSize(0)));
        mockMvc.perform(get("/api/routines/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(get("/api/routines/{id}", id).header(AUTHORIZATION, bearer(mina)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/routines/{id}", id).header(AUTHORIZATION, bearer(tae)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mine").value(true));
        mockMvc.perform(get("/api/me/routines").header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("PRIVATE"));

        changeVisibility(tae, id, "PUBLIC").andExpect(status().isOk());
        mockMvc.perform(get("/api/routines")).andExpect(jsonPath("$.items", hasSize(1)));
    }

    @Test
    @DisplayName("입력 오류: 작성자가 공개 여부를 HIDDEN으로 요청 → 400 (숨김은 관리자 기능), 상태 그대로")
    void ownerCannotHide() throws Exception {
        long id = createRoutine(tae, simple("숨기려는 루틴", 3));
        changeVisibility(tae, id, "HIDDEN")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("PUBLIC 또는 PRIVATE")));
        mockMvc.perform(get("/api/routines/{id}", id)).andExpect(jsonPath("$.status").value("PUBLIC"));
    }

    // ───────────── 수정·삭제 ─────────────

    @Test
    @DisplayName("정상: 3일 루틴을 5일 루틴으로 수정 → 할 일이 새 내용으로 교체되고 수정 시각만 바뀜")
    void updateReplacesItems() throws Exception {
        long id = createRoutine(tae, simple("처음 제목", 3));
        clock.advance(Duration.ofHours(1));

        mockMvc.perform(put("/api/routines/{id}", id)
                        .header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(routine("바꾼 제목", "WORKOUT", 45,
                                List.of(day("스쿼트"), day("런지"), restDay(), day("플랭크", "버피"), day("달리기"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("바꾼 제목"))
                .andExpect(jsonPath("$.category").value("WORKOUT"))
                .andExpect(jsonPath("$.durationDays").value(5))
                .andExpect(jsonPath("$.restDays").value(1))
                .andExpect(jsonPath("$.createdAt").value("2026-12-07T09:00:00"))
                .andExpect(jsonPath("$.updatedAt").value("2026-12-07T10:00:00"));

        assertThat(itemCount(id)).isEqualTo(5);
        mockMvc.perform(get("/api/routines/{id}", id))
                .andExpect(jsonPath("$.days[0].items[0].content").value("스쿼트"))
                .andExpect(jsonPath("$.days[3].items", hasSize(2)));
    }

    @Test
    @DisplayName("정상: 도전 기록이 없는 루틴 삭제 → 204, 루틴과 할 일이 실제로 지워지고 상세는 404")
    void deleteWithoutRecords() throws Exception {
        long id = createRoutine(tae, simple("지울 루틴", 3));

        mockMvc.perform(delete("/api/routines/{id}", id).header(AUTHORIZATION, bearer(tae)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/routines/{id}", id)).andExpect(status().isNotFound());
        assertThat(routineCount()).isZero();
        assertThat(totalItemCount()).isZero();
    }

    // ───────────── 목록 ─────────────

    @Test
    @DisplayName("정상: 공개 목록은 새로 올린 순, 분야·기간 범위·하루 시간으로 거를 수 있음")
    void listNewestWithFilters() throws Exception {
        createRoutine(tae, routine("토익 7일", "STUDY", 60, everyday(7)));
        clock.advance(Duration.ofMinutes(1));
        createRoutine(mina, routine("헬스 30일", "WORKOUT", 40, everyday(30)));
        clock.advance(Duration.ofMinutes(1));
        createRoutine(tae, routine("명상 3일", "MIND", 10, everyday(3)));

        mockMvc.perform(get("/api/routines").param("sort", "new"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].title").value(org.hamcrest.Matchers.contains("명상 3일", "헬스 30일", "토익 7일")))
                .andExpect(jsonPath("$.items[1].owner.nickname").value("민아"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.hasNext").value(false));

        listTitles("category", "STUDY").andExpect(jsonPath("$.items[*].title").value(org.hamcrest.Matchers.contains("토익 7일")));
        listTitles("maxDays", "7").andExpect(jsonPath("$.items", hasSize(2)));
        listTitles("minDays", "30").andExpect(jsonPath("$.items[*].title").value(org.hamcrest.Matchers.contains("헬스 30일")));
        listTitles("maxMinutes", "40").andExpect(jsonPath("$.items", hasSize(2)));
    }

    @Test
    @DisplayName("정상: 하트 순(total) 목록은 하트가 많은 루틴이 먼저, 같으면 새 루틴 먼저")
    void listByHearts() throws Exception {
        long older = createRoutine(tae, simple("하트 많은 옛 루틴", 3));
        clock.advance(Duration.ofMinutes(1));
        createRoutine(tae, simple("새 루틴", 3));
        jdbcTemplate.update("UPDATE routines SET heart_count = 5 WHERE id = ?", older);

        mockMvc.perform(get("/api/routines").param("sort", "total"))
                .andExpect(jsonPath("$.items[*].title").value(org.hamcrest.Matchers.contains("하트 많은 옛 루틴", "새 루틴")))
                .andExpect(jsonPath("$.items[0].heartCount").value(5));
    }

    @Test
    @DisplayName("정상: 루틴 21개 → 첫 쪽 20개(hasNext true), 둘째 쪽 1개(hasNext false)")
    void listPaging() throws Exception {
        for (int i = 1; i <= 21; i++) {
            createRoutine(tae, simple("루틴 " + i, 1));
            clock.advance(Duration.ofSeconds(1));
        }
        mockMvc.perform(get("/api/routines"))
                .andExpect(jsonPath("$.items", hasSize(20)))
                .andExpect(jsonPath("$.items[0].title").value("루틴 21"))
                .andExpect(jsonPath("$.hasNext").value(true));
        mockMvc.perform(get("/api/routines").param("page", "1"))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].title").value("루틴 1"))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    @DisplayName("입력 오류: 없는 정렬 기준·최소 기간 > 최대 기간·없는 분야로 목록 요청 → 400")
    void listInvalidFilters() throws Exception {
        mockMvc.perform(get("/api/routines").param("sort", "popular"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("정렬 기준")));
        mockMvc.perform(get("/api/routines").param("minDays", "30").param("maxDays", "7"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("최소 기간이 최대 기간보다")));
        mockMvc.perform(get("/api/routines").param("category", "SLEEP"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_INPUT"));
    }

    @Test
    @DisplayName("입력 오류: 가입하지 않은 사용자 번호로 사용자별 루틴 조회 → 404")
    void userRoutinesOfUnknownUser() throws Exception {
        mockMvc.perform(get("/api/users/{userId}/routines", 9999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("사용자를 찾을 수 없습니다."));
    }

    // ───────────── 도우미 ─────────────

    private ResultActions changeVisibility(String token, long id, String visibility) throws Exception {
        return mockMvc.perform(patch("/api/routines/{id}/visibility", id)
                .header(AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("visibility", visibility)));
    }

    private ResultActions listTitles(String param, String value) throws Exception {
        return mockMvc.perform(get("/api/routines").param(param, value)).andExpect(status().isOk());
    }

    private int itemCount(long routineId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM routine_items WHERE routine_id = ?",
                Integer.class, routineId);
    }

    private int totalItemCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM routine_items", Integer.class);
    }

    private int routineCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM routines", Integer.class);
    }
}
