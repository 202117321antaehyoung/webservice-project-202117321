package kr.ac.jbnu.ath.webserviceproject202117321.trial;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.simple;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 중복 요청: 같은 사람의 요청이 "동시에" 들어오는 상황 (연속 클릭, 여러 탭).
 * 서비스의 검사(같은 루틴 진행 중인지, 10개 미만인지, 아직 완료 전인지)는 동시에 들어온 요청을 모두 통과시킬 수 있다.
 * 사용자 행·도전 행 잠금과 DB 유니크 제약이 하나만 반영되게 막는지 확인한다.
 */
@DisplayName("중복 요청: 따라 하기 동시 요청")
class TrialConcurrencyTest extends ApiTestSupport {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("같은 루틴 따라 하기를 동시에 5번 → 201은 1건, 나머지 4건은 409, 도전·일차 기록·체크리스트는 1건분만 저장")
    void sameRoutineConcurrently() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        String mina = signupAndLogin("mina@example.com", "민아");
        long routineId = createRoutine(tae, simple("3일 루틴", 3));

        List<Callable<MockHttpServletResponse>> requests = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            requests.add(() -> startTrialRequest(mina, routineId, today()).andReturn().getResponse());
        }
        List<MockHttpServletResponse> responses = runAtOnce(requests);

        assertThat(statuses(responses)).filteredOn(s -> s == 201).hasSize(1);
        assertThat(statuses(responses)).filteredOn(s -> s == 409).hasSize(4);
        assertThat(messagesOf409(responses)).allMatch(m -> m.startsWith("이미 이 루틴에 도전하고 있습니다."));
        assertThat(count("trials")).isEqualTo(1);
        assertThat(count("trial_days")).isEqualTo(3);
        assertThat(count("trial_items")).isEqualTo(3);
    }

    @Test
    @DisplayName("동시 도전 9개에서 서로 다른 루틴 2개를 동시에 시작 → 1건만 성공(10개 유지), 다른 1건은 409")
    void maxActiveConcurrently() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        String mina = signupAndLogin("mina@example.com", "민아");
        List<Long> routineIds = new ArrayList<>();
        for (int i = 1; i <= 11; i++) {
            routineIds.add(createRoutine(tae, simple("루틴 " + i, 3)));
        }
        for (int i = 0; i < 9; i++) {
            startTrial(mina, routineIds.get(i), today());
        }

        // 유니크 제약은 "개수"를 막지 못하므로, 사용자 행 잠금이 없으면 둘 다 "9개 < 10"을 보고 저장될 수 있다
        List<MockHttpServletResponse> responses = runAtOnce(List.of(
                () -> startTrialRequest(mina, routineIds.get(9), today()).andReturn().getResponse(),
                () -> startTrialRequest(mina, routineIds.get(10), today()).andReturn().getResponse()));

        assertThat(statuses(responses)).containsExactlyInAnyOrder(201, 409);
        assertThat(messagesOf409(responses)).allMatch(m -> m.startsWith("동시에 진행할 수 있는 도전은 10개까지입니다."));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM trials WHERE status = 'ACTIVE'", Integer.class))
                .isEqualTo(10);
    }

    @Test
    @DisplayName("같은 일차 완료를 동시에 5번 → 200은 1건, 나머지 4건은 409, 완료 일차 수 1·완료한 일차 기록 1행")
    void completeSameDayConcurrently() throws Exception {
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

        List<Callable<MockHttpServletResponse>> requests = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            requests.add(() -> mockMvc.perform(post("/api/trials/{id}/days/1/complete", trialId)
                    .header(AUTHORIZATION, bearer(mina))).andReturn().getResponse());
        }
        List<MockHttpServletResponse> responses = runAtOnce(requests);

        assertThat(statuses(responses)).filteredOn(s -> s == 200).hasSize(1);
        assertThat(statuses(responses)).filteredOn(s -> s == 409).hasSize(4);
        assertThat(jdbcTemplate.queryForObject("SELECT done_days FROM trials WHERE id = ?", Integer.class, trialId))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM trial_days WHERE trial_id = ? AND done = TRUE", Integer.class, trialId))
                .isEqualTo(1);
    }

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

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
