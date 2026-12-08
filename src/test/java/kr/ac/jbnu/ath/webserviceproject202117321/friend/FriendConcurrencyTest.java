package kr.ac.jbnu.ath.webserviceproject202117321.friend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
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
 * 중복 요청: 친구 요청·답이 "동시에" 들어오는 상황 (연속 클릭, 두 사람이 서로에게 동시에 요청).
 * 서비스 검사("대기 중인 요청이 없는지", "아직 PENDING인지")만으로는 동시에 들어온 요청이 모두 통과할 수 있다.
 * 사용자 행·관계 줄 잠금과 pair_key 유니크 제약이 관계를 한 줄, 한 결과로만 남기는지 확인한다.
 */
@DisplayName("중복 요청: 친구 동시 요청")
class FriendConcurrencyTest extends ApiTestSupport {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("같은 친구 요청을 동시에 5번 → 201은 1건, 나머지 4건은 409, 관계 1줄(PENDING)")
    void sameRequestConcurrently() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        signupAndLogin("mina@example.com", "민아");

        List<Callable<MockHttpServletResponse>> requests = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            requests.add(() -> friendRequest(tae, "민아"));
        }
        List<MockHttpServletResponse> responses = runAtOnce(requests);

        assertThat(statuses(responses)).filteredOn(s -> s == 201).hasSize(1);
        assertThat(statuses(responses)).filteredOn(s -> s == 409).hasSize(4);
        assertThat(jdbcTemplate.queryForList("SELECT status FROM friendships", String.class)).containsExactly("PENDING");
    }

    @Test
    @DisplayName("두 사람이 서로에게 동시에 요청 (3번 반복) → 매번 201 1건 + 409 1건('먼저 보냈다' 안내), 관계 1줄")
    void crossRequestsConcurrently() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        String mina = signupAndLogin("mina@example.com", "민아");

        for (int round = 0; round < 3; round++) {
            List<MockHttpServletResponse> responses = runAtOnce(List.of(
                    () -> friendRequest(tae, "민아"),
                    () -> friendRequest(mina, "태형")));

            assertThat(statuses(responses)).containsExactlyInAnyOrder(201, 409);
            assertThat(messageOf409(responses)).endsWith("먼저 친구 요청을 보냈습니다. 받은 요청에서 수락해 주세요.");
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM friendships", Integer.class)).isEqualTo(1);

            // 다음 반복을 위해 보낸 사람이 요청을 취소 → 다시 둘 다 요청할 수 있는 상태
            long id = jdbcTemplate.queryForObject("SELECT id FROM friendships", Long.class);
            String requester = 201 == responses.get(0).getStatus() ? tae : mina;
            mockMvc.perform(post("/api/friends/requests/{id}/cancel", id).header(AUTHORIZATION, bearer(requester)))
                    .andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("받은 사람의 수락과 보낸 사람의 취소가 동시에 → 하나만 200, 다른 하나는 409, 최종 상태는 성공한 쪽 결과")
    void acceptAndCancelConcurrently() throws Exception {
        String tae = signupAndLogin("tae@example.com", "태형");
        String mina = signupAndLogin("mina@example.com", "민아");
        String created = friendRequest(tae, "민아").getContentAsString(StandardCharsets.UTF_8);
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        List<MockHttpServletResponse> responses = runAtOnce(List.of(
                () -> mockMvc.perform(post("/api/friends/requests/{id}/accept", id).header(AUTHORIZATION, bearer(mina)))
                        .andReturn().getResponse(),
                () -> mockMvc.perform(post("/api/friends/requests/{id}/cancel", id).header(AUTHORIZATION, bearer(tae)))
                        .andReturn().getResponse()));

        assertThat(statuses(responses)).containsExactlyInAnyOrder(200, 409);
        String expected = responses.get(0).getStatus() == 200 ? "ACCEPTED" : "CANCELED";
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM friendships WHERE id = ?", String.class, id))
                .isEqualTo(expected);
    }

    private MockHttpServletResponse friendRequest(String token, String nickname) throws Exception {
        return mockMvc.perform(post("/api/friends/requests")
                        .header(AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("nickname", nickname)))
                .andReturn().getResponse();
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

    private static String messageOf409(List<MockHttpServletResponse> responses) throws Exception {
        for (MockHttpServletResponse response : responses) {
            if (response.getStatus() == 409) {
                return JsonPath.read(response.getContentAsString(StandardCharsets.UTF_8), "$.message");
            }
        }
        return "";
    }
}
