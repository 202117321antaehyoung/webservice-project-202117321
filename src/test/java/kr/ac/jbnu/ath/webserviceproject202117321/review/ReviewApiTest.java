package kr.ac.jbnu.ath.webserviceproject202117321.review;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.simple;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;

import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import kr.ac.jbnu.ath.webserviceproject202117321.support.StatsFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 후기·하트 API 테스트 (M3-3).
 * 테스트 이름은 "검증 상황: 준비 → 동작 → 예상 결과" 순서 (보고서 04장 표의 재료).
 * 테스트 시계의 오늘은 2026-12-07(월). 1일 루틴은 오늘 시작해 1일차를 완료하면 바로 완주가 된다.
 */
@DisplayName("후기·하트 API")
class ReviewApiTest extends ApiTestSupport {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ReviewRepository reviewRepository;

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
    @DisplayName("정상: 1일 루틴을 달성률 100%로 완주 → 후기+하트 201, 루틴 하트 수 1(하트 후기 수와 같음)·이번 주 하트 1, 도전 상세는 '후기 남김'")
    void writeWithHeart() throws Exception {
        long routineId = createRoutine(tae, simple("1일 루틴", 1));
        long trialId = startTrial(mina, routineId, today());
        trialDetail(mina, trialId)
                .andExpect(jsonPath("$.review.canWrite").value(false)); // 완주 전에는 후기 칸이 닫혀 있다

        passDay(mina, trialId, 1);
        trialDetail(mina, trialId)
                .andExpect(jsonPath("$.trial.status").value("COMPLETED"))
                .andExpect(jsonPath("$.review.canWrite").value(true))
                .andExpect(jsonPath("$.review.canHeart").value(true))
                .andExpect(jsonPath("$.review.heartGuide").doesNotExist());

        reviewRequest(mina, trialId, true, "아침이 가벼워졌어요")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hearted").value(true))
                .andExpect(jsonPath("$.comment").value("아침이 가벼워졌어요"))
                .andExpect(jsonPath("$.achievementRate").value(100))
                .andExpect(jsonPath("$.taste").value(false))
                .andExpect(jsonPath("$.tasteDays").doesNotExist())
                .andExpect(jsonPath("$.reviewer.nickname").value("민아"))
                .andExpect(jsonPath("$.reviewer.title").doesNotExist()); // 7일 미만 루틴이라 칭호 없음

        assertThat(heartCount(routineId)).isEqualTo(1);
        assertThat(reviewRepository.countHearted(routineId)).isEqualTo(1);
        mockMvc.perform(get("/api/routines/{id}", routineId))
                .andExpect(jsonPath("$.heartCount").value(1))
                .andExpect(jsonPath("$.stats.weeklyHeartCount").value(1))
                .andExpect(jsonPath("$.stats.endedCount").value(1))
                .andExpect(jsonPath("$.stats.completedCount").value(1))
                .andExpect(jsonPath("$.stats.completionRate").doesNotExist()); // 5건 미만이라 %는 아직 없음
        trialDetail(mina, trialId)
                .andExpect(jsonPath("$.review.canWrite").value(false))
                .andExpect(jsonPath("$.review.written.hearted").value(true))
                .andExpect(jsonPath("$.review.written.comment").value("아침이 가벼워졌어요"));
        mockMvc.perform(get("/api/routines/{id}/reviews", routineId)) // 로그인 없이도 볼 수 있다
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].reviewer.nickname").value("민아"))
                .andExpect(jsonPath("$.items[0].reviewer.email").doesNotExist())
                .andExpect(jsonPath("$.items[0].achievementRate").value(100))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    @DisplayName("하트 조건: 2일 중 1일만 완료하고 날짜가 지난 도전(달성률 50%)에 하트 → 409·후기도 저장 안 됨 → 하트 빼고 다시 보내면 201, 이때 도전이 완주로 저장됨")
    void heartNeedsSeventyPercent() throws Exception {
        long routineId = createRoutine(tae, simple("2일 루틴", 2));
        long trialId = startTrial(mina, routineId, today());
        passDay(mina, trialId, 1);
        clock.advance(Duration.ofDays(2)); // 2일차(12/8)를 놓치고 12/9가 됨
        mina = loginToken("mina@example.com");

        trialDetail(mina, trialId)
                .andExpect(jsonPath("$.trial.status").value("COMPLETED")) // 날짜로 계산한 상태
                .andExpect(jsonPath("$.review.canWrite").value(true))
                .andExpect(jsonPath("$.review.canHeart").value(false))
                .andExpect(jsonPath("$.review.heartGuide").value(containsString("달성률 70% 이상")));
        assertThat(trialStatus(trialId)).isEqualTo("ACTIVE"); // 조회는 DB를 바꾸지 않는다

        reviewRequest(mina, trialId, true, "절반만 했어요")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"))
                .andExpect(jsonPath("$.message").value(containsString("(이 도전의 달성률 50%)")))
                .andExpect(jsonPath("$.message").value(containsString("하트 없이 후기만 남길 수 있습니다.")));
        assertThat(count("reviews")).isZero();

        reviewRequest(mina, trialId, false, "절반만 했어요")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hearted").value(false))
                .andExpect(jsonPath("$.achievementRate").value(50));
        assertThat(trialStatus(trialId)).isEqualTo("COMPLETED"); // 후기 저장 때 끝 처리도 함께 저장
        assertThat(jdbcTemplate.queryForObject("SELECT ended_at FROM trials WHERE id = ?", LocalDateTime.class, trialId))
                .isEqualTo(LocalDateTime.of(2026, 12, 9, 0, 0)); // 마지막 일차(12/8)가 끝난 순간
        assertThat(heartCount(routineId)).isZero();
    }

    @Test
    @DisplayName("하트는 같은 루틴에 한 번: 1일 루틴을 두 번 완주 → 첫 도전은 하트만(한 줄 평 없이) 201, 두 번째 도전 하트는 409 → 후기만은 201, 하트 수 1 그대로")
    void oneHeartPerRoutine() throws Exception {
        long routineId = createRoutine(tae, simple("1일 루틴", 1));
        long first = startTrial(mina, routineId, today());
        passDay(mina, first, 1);
        reviewRequest(mina, first, true, "")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.comment").value(""));

        long second = startTrial(mina, routineId, today()); // 끝난 루틴은 다시 시작할 수 있다
        passDay(mina, second, 1);
        trialDetail(mina, second)
                .andExpect(jsonPath("$.review.canWrite").value(true))
                .andExpect(jsonPath("$.review.canHeart").value(false))
                .andExpect(jsonPath("$.review.heartGuide").value(startsWith("이 루틴에는 이미 하트를 주었습니다.")));
        reviewRequest(mina, second, true, "두 번째도 좋았어요")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(startsWith("이 루틴에는 이미 하트를 주었습니다.")));
        reviewRequest(mina, second, false, "두 번째도 좋았어요")
                .andExpect(status().isCreated());

        assertThat(count("reviews")).isEqualTo(2);
        assertThat(heartCount(routineId)).isEqualTo(1);
        assertThat(reviewRepository.countHearted(routineId)).isEqualTo(1);
    }

    @Test
    @DisplayName("맛보기(교환) 도전은 후기만: 하트 → 409, 후기 → 201, 후기 목록에 '맛보기 3일'·그 도전의 달성률")
    void tasteReviewHasNoHeart() throws Exception {
        long routineId = createRoutine(tae, simple("7일 루틴", 7));
        long taeId = userRepository.findByEmail("tae@example.com").orElseThrow().getId();
        long minaId = userRepository.findByEmail("mina@example.com").orElseThrow().getId();
        // 교환(M4)이 아직 없어서, 3일 맛보기를 끝까지 한 기록을 DB에 바로 넣는다 (3일 중 2일 완료)
        long trialId = new StatsFixtures(jdbcTemplate).trial(minaId, routineId, taeId, "TASTE", "COMPLETED",
                LocalDate.of(2026, 12, 1), 3, 3, 2, LocalDateTime.of(2026, 12, 4, 0, 0));

        reviewRequest(mina, trialId, true, "앞부분이 좋았어요")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(startsWith("맛보기 도전에는 하트를 줄 수 없습니다.")));
        reviewRequest(mina, trialId, false, "앞부분이 좋았어요")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taste").value(true))
                .andExpect(jsonPath("$.tasteDays").value(3));

        mockMvc.perform(get("/api/routines/{id}/reviews", routineId))
                .andExpect(jsonPath("$.items[0].taste").value(true))
                .andExpect(jsonPath("$.items[0].tasteDays").value(3))
                .andExpect(jsonPath("$.items[0].achievementRate").value(66)); // 2/3 = 66.6… → 내림
        assertThat(heartCount(routineId)).isZero();
    }

    @Test
    @DisplayName("후기 목록: 공개 루틴은 로그인 없이 최신순 / 비공개로 바꾸면 다른 사람은 404·작성자는 200 / 삭제(비활성화)하면 작성자도 404")
    void reviewListVisibility() throws Exception {
        long routineId = createRoutine(tae, simple("1일 루틴", 1));
        long minaTrial = startTrial(mina, routineId, today());
        passDay(mina, minaTrial, 1);
        reviewRequest(mina, minaTrial, true, "민아 후기").andExpect(status().isCreated());
        clock.advance(Duration.ofMinutes(10));
        long junhoTrial = startTrial(junho, routineId, today());
        passDay(junho, junhoTrial, 1);
        reviewRequest(junho, junhoTrial, false, "준호 후기").andExpect(status().isCreated());

        mockMvc.perform(get("/api/routines/{id}/reviews", routineId))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].comment").value("준호 후기")) // 최신순
                .andExpect(jsonPath("$.items[1].comment").value("민아 후기"));

        mockMvc.perform(patch("/api/routines/{id}/visibility", routineId)
                        .header(AUTHORIZATION, bearer(tae))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("visibility", "PRIVATE")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/routines/{id}/reviews", routineId)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/routines/{id}/reviews", routineId).header(AUTHORIZATION, bearer(mina)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/routines/{id}/reviews", routineId).header(AUTHORIZATION, bearer(tae)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)));

        mockMvc.perform(delete("/api/routines/{id}", routineId).header(AUTHORIZATION, bearer(tae)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/routines/{id}/reviews", routineId).header(AUTHORIZATION, bearer(tae)))
                .andExpect(status().isNotFound());
    }

    // ───────────── 상태·중복 ─────────────

    @Test
    @DisplayName("중복: 같은 도전에 후기를 두 번 → 두 번째는 409(DUPLICATE), 후기 1건·하트 수 1 그대로")
    void secondReviewIsRejected() throws Exception {
        long routineId = createRoutine(tae, simple("1일 루틴", 1));
        long trialId = startTrial(mina, routineId, today());
        passDay(mina, trialId, 1);
        reviewRequest(mina, trialId, true, "첫 후기").andExpect(status().isCreated());

        reviewRequest(mina, trialId, false, "또 쓰기")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"))
                .andExpect(jsonPath("$.message").value("이미 후기를 남긴 도전입니다."));
        assertThat(count("reviews")).isEqualTo(1);
        assertThat(heartCount(routineId)).isEqualTo(1);
    }

    @Test
    @DisplayName("상태: 아직 진행 중인 도전(3일 중 1일차 완료) → 409, 마지막 일차 날짜 안내, 후기 0건")
    void activeTrialCannotBeReviewed() throws Exception {
        long routineId = createRoutine(tae, simple("3일 루틴", 3));
        long trialId = startTrial(mina, routineId, today());
        passDay(mina, trialId, 1);

        reviewRequest(mina, trialId, true, "아직 하는 중")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(startsWith("아직 진행 중인 도전입니다. 마지막 일차(2026-12-09)")));
        assertThat(count("reviews")).isZero();
    }

    @Test
    @DisplayName("상태: 중도 포기한 도전·시작 전에 취소한 도전 → 둘 다 409 (끝까지 간 도전만 후기 가능)")
    void quitOrCanceledTrialCannotBeReviewed() throws Exception {
        long quitTrial = startTrial(mina, createRoutine(tae, simple("3일 루틴 A", 3)), today());
        quitTrial(mina, quitTrial).andExpect(jsonPath("$.status").value("QUIT"));
        long canceledTrial = startTrial(mina, createRoutine(tae, simple("3일 루틴 B", 3)), today().plusDays(1));
        quitTrial(mina, canceledTrial).andExpect(jsonPath("$.status").value("CANCELED"));

        for (long trialId : new long[]{quitTrial, canceledTrial}) {
            reviewRequest(mina, trialId, false, "그만뒀어요")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("끝까지 간 도전(완주·맛보기 완료)에만 후기를 남길 수 있습니다."));
        }
        assertThat(count("reviews")).isZero();
    }

    // ───────────── 입력·권한 ─────────────

    @Test
    @DisplayName("입력: 한 줄 평도 하트도 없음 / 한 줄 평 201자 / hearted 빠짐 → 모두 400 VALIDATION_FAILED, 후기 0건")
    void invalidInput() throws Exception {
        long routineId = createRoutine(tae, simple("1일 루틴", 1));
        long trialId = startTrial(mina, routineId, today());
        passDay(mina, trialId, 1);

        reviewRequest(mina, trialId, false, "   ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value("한 줄 평을 쓰거나 하트를 골라 주세요."));
        reviewRequest(mina, trialId, true, "가".repeat(201))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("200자 이하")));
        reviewRequest(mina, trialId, null, "하트를 고르지 않음")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("하트를 줄지")));
        assertThat(count("reviews")).isZero();
    }

    @Test
    @DisplayName("권한: 남의 도전에 후기 → 403 / 로그인 없이 → 401 / 없는 도전 → 404, 후기 0건")
    void permissions() throws Exception {
        long routineId = createRoutine(tae, simple("1일 루틴", 1));
        long trialId = startTrial(mina, routineId, today());
        passDay(mina, trialId, 1);

        reviewRequest(junho, trialId, false, "남의 도전")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("내 도전에만 후기를 남길 수 있습니다."));
        mockMvc.perform(post("/api/trials/{id}/review", trialId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("hearted", false, "comment", "로그인 없음")))
                .andExpect(status().isUnauthorized());
        reviewRequest(mina, 9999, false, "없는 도전")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("도전을 찾을 수 없습니다."));
        assertThat(count("reviews")).isZero();
    }

    // ───────────── 도우미 ─────────────

    private org.springframework.test.web.servlet.ResultActions trialDetail(String token, long trialId) throws Exception {
        return mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
    }

    private int heartCount(long routineId) {
        return jdbcTemplate.queryForObject("SELECT heart_count FROM routines WHERE id = ?", Integer.class, routineId);
    }

    private String trialStatus(long trialId) {
        return jdbcTemplate.queryForObject("SELECT status FROM trials WHERE id = ?", String.class, trialId);
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
