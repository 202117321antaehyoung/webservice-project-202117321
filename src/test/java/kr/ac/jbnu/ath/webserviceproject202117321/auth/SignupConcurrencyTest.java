package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.jayway.jsonpath.JsonPath;
import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 중복 요청 테스트: 같은 이메일로 여러 요청이 "동시에" 들어오는 상황.
 * 서비스의 중복 검사(existsByEmail)는 동시에 들어온 요청을 모두 통과시킬 수 있다.
 * 그래도 DB 유니크 제약이 하나만 저장되게 막는지 확인한다.
 */
@DisplayName("중복 요청: 동시 회원가입")
class SignupConcurrencyTest extends ApiTestSupport {

    @Test
    @DisplayName("같은 이메일로 5개 요청이 동시에 와도 1명만 저장되고 나머지 4개는 409 DUPLICATE")
    void concurrentSignupWithSameEmail() throws Exception {
        int requestCount = 5;
        ExecutorService pool = Executors.newFixedThreadPool(requestCount);
        CountDownLatch ready = new CountDownLatch(requestCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < requestCount; i++) {
                String nickname = "동시가입" + i; // 닉네임은 모두 달라서 이메일 중복만 걸린다
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await(); // 5개 스레드가 모두 준비되면 한꺼번에 출발
                    return signup("same@example.com", PASSWORD, nickname).andReturn().getResponse();
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Integer> statuses = new ArrayList<>();
            List<String> conflictMessages = new ArrayList<>();
            for (Future<MockHttpServletResponse> future : futures) {
                MockHttpServletResponse response = future.get(30, TimeUnit.SECONDS);
                statuses.add(response.getStatus());
                if (response.getStatus() == 409) {
                    String body = response.getContentAsString(StandardCharsets.UTF_8);
                    assertThat((String) JsonPath.read(body, "$.code")).isEqualTo("DUPLICATE");
                    conflictMessages.add(JsonPath.read(body, "$.message"));
                }
            }

            assertThat(statuses).filteredOn(status -> status == 201).hasSize(1);
            assertThat(statuses).filteredOn(status -> status == 409).hasSize(requestCount - 1);
            assertThat(conflictMessages).containsOnly("이미 가입된 이메일입니다.");
            assertThat(userRepository.count()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
}
