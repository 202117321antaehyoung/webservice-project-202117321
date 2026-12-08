package kr.ac.jbnu.ath.webserviceproject202117321.review;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.simple;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.jayway.jsonpath.JsonPath;
import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 중복 요청: 후기·하트 요청이 "동시에" 들어오는 상황.
 * 같은 도전의 후기는 사용자 행·도전 행 잠금과 유니크 제약(uk_reviews_trial)이 1건만 남기고,
 * 여러 사람의 하트는 UPDATE 한 문장(heart_count = heart_count + 1)이라 숫자가 빠지지 않는지 확인한다.
 */
@DisplayName("중복 요청: 후기·하트 동시 요청")
class ReviewConcurrencyTest extends ApiTestSupport {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ReviewRepository reviewRepository;

    @Test
    @DisplayName("같은 도전에 후기+하트를 동시에 5번 → 201은 1건, 나머지 4건은 409, 후기 1건·하트 수 1")
    void sameReviewConcurrently() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        String mina = signupAndLogin("mina@example.com", "민아");
        long routineId = createRoutine(tae, simple("1일 루틴", 1));
        long trialId = startTrial(mina, routineId, today());
        passDay(mina, trialId, 1);

        List<Callable<MockHttpServletResponse>> requests = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            requests.add(() -> reviewRequest(mina, trialId, true, "동시에 누름").andReturn().getResponse());
        }
        List<MockHttpServletResponse> responses = runAtOnce(requests);

        assertThat(statuses(responses)).filteredOn(s -> s == 201).hasSize(1);
        assertThat(statuses(responses)).filteredOn(s -> s == 409).hasSize(4);
        assertThat(messagesOf409(responses)).allMatch(m -> m.equals("이미 후기를 남긴 도전입니다."));
        assertThat(count("reviews")).isEqualTo(1);
        assertThat(heartCount(routineId)).isEqualTo(1);
    }

    @Test
    @DisplayName("5명이 같은 루틴에 동시에 하트 → 모두 201, 하트 수 5 = 하트를 준 후기 5건 (동시에 더해도 숫자가 빠지지 않음)")
    void heartsFromManyUsersConcurrently() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        long routineId = createRoutine(tae, simple("1일 루틴", 1));
        List<String> tokens = new ArrayList<>();
        List<Long> trialIds = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            String token = signupAndLogin("user" + i + "@example.com", "사용자" + i);
            long trialId = startTrial(token, routineId, today());
            passDay(token, trialId, 1);
            tokens.add(token);
            trialIds.add(trialId);
        }

        List<Callable<MockHttpServletResponse>> requests = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            String token = tokens.get(i);
            long trialId = trialIds.get(i);
            requests.add(() -> reviewRequest(token, trialId, true, "좋아요").andReturn().getResponse());
        }
        List<MockHttpServletResponse> responses = runAtOnce(requests);

        assertThat(statuses(responses)).containsOnly(201);
        assertThat(heartCount(routineId)).isEqualTo(5);
        assertThat(reviewRepository.countHearted(routineId)).isEqualTo(5);
    }

    // ───────────── 도우미 ─────────────

    /** 요청들을 스레드마다 하나씩 준비시킨 뒤 한꺼번에 출발시킨다 */
    private static List<MockHttpServletResponse> runAtOnce(List<Callable<MockHttpServletResponse>> requests)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(requests.size());
        CountDownLatch ready = new CountDownLatch(requests.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<MockHttpServletResponse>> futures = new ArrayList<>();
            for (Callable<MockHttpServletResponse> request : requests) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return request.call();
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<MockHttpServletResponse> responses = new ArrayList<>();
            for (Future<MockHttpServletResponse> future : futures) {
                responses.add(future.get(30, TimeUnit.SECONDS));
            }
            return responses;
        } finally {
            pool.shutdownNow();
        }
    }

    private static List<Integer> statuses(List<MockHttpServletResponse> responses) {
        return responses.stream().map(MockHttpServletResponse::getStatus).toList();
    }

    private static List<String> messagesOf409(List<MockHttpServletResponse> responses) throws Exception {
        List<String> messages = new ArrayList<>();
        for (MockHttpServletResponse response : responses) {
            if (response.getStatus() == 409) {
                messages.add(JsonPath.read(response.getContentAsString(StandardCharsets.UTF_8), "$.message"));
            }
        }
        return messages;
    }

    private int heartCount(long routineId) {
        return jdbcTemplate.queryForObject("SELECT heart_count FROM routines WHERE id = ?", Integer.class, routineId);
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
