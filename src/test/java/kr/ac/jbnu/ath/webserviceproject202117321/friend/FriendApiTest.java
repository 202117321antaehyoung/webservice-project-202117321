package kr.ac.jbnu.ath.webserviceproject202117321.friend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("친구 API")
class FriendApiTest extends ApiTestSupport {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String tae;
    private String mina;

    @BeforeEach
    void setUp() throws Exception {
        tae = signupAndLogin("tae@example.com", "태형");
        mina = signupAndLogin("mina@example.com", "민아");
    }

    // ───────────── 정상 ─────────────

    @Test
    @DisplayName("정상: 태형이 민아에게 요청 → 201 PENDING(보낸 요청) → 민아의 받은 요청 1건 → 수락 → 둘 다 친구 목록에 서로가 보이고 대기 요청은 없음")
    void requestAndAccept() throws Exception {
        long id = requestId(tae, "민아");
        mockMvc.perform(get("/api/friends/requests").header(AUTHORIZATION, bearer(mina)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.received", hasSize(1)))
                .andExpect(jsonPath("$.received[0].direction").value("RECEIVED"))
                .andExpect(jsonPath("$.received[0].user.nickname").value("태형"))
                .andExpect(jsonPath("$.sent", hasSize(0)));
        mockMvc.perform(get("/api/friends/requests").header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.sent", hasSize(1)))
                .andExpect(jsonPath("$.sent[0].user.nickname").value("민아"));

        accept(mina, id).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.respondedAt").isNotEmpty());

        mockMvc.perform(get("/api/friends").header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].user.nickname").value("민아"));
        mockMvc.perform(get("/api/friends").header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].user.nickname").value("태형"));
        mockMvc.perform(get("/api/friends/requests").header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.received", hasSize(0)));
    }

    @Test
    @DisplayName("정상: 닉네임 대소문자·앞뒤 공백 무시 → 'Tom'으로 가입한 사람에게 ' tom '으로 요청해도 Tom에게 감")
    void nicknameIgnoresCase() throws Exception {
        signupAndLogin("tom@example.com", "Tom");
        request(tae, " tom ").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.direction").value("SENT"))
                .andExpect(jsonPath("$.user.nickname").value("Tom"));
    }

    @Test
    @DisplayName("정상: 거절 → 대기 요청에서 사라짐 → 이번에는 민아가 태형에게 요청 → 같은 관계 줄(번호 그대로)을 다시 PENDING으로, 보낸 사람은 민아")
    void rejectThenRequestAgain() throws Exception {
        long id = requestId(tae, "민아");
        reject(mina, id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        mockMvc.perform(get("/api/friends/requests").header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.sent", hasSize(0)));

        request(mina, "태형").andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.direction").value("SENT"));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM friendships", Integer.class)).isEqualTo(1);
        mockMvc.perform(get("/api/friends/requests").header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.received[0].user.nickname").value("민아"));
    }

    @Test
    @DisplayName("정상: 보낸 요청 취소 → CANCELED, 민아의 받은 요청에서 사라짐 → 다시 요청 가능")
    void cancelThenRequestAgain() throws Exception {
        long id = requestId(tae, "민아");
        cancel(tae, id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELED"));
        mockMvc.perform(get("/api/friends/requests").header(AUTHORIZATION, bearer(mina)))
                .andExpect(jsonPath("$.received", hasSize(0)));

        request(tae, "민아").andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @DisplayName("정상: 친구가 된 뒤 민아가 삭제 → 204, 둘 다 친구 목록 0명, DB 상태 REMOVED → 다시 요청 가능")
    void removeThenRequestAgain() throws Exception {
        long id = requestId(tae, "민아");
        accept(mina, id).andExpect(status().isOk());

        remove(mina, id).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/friends").header(AUTHORIZATION, bearer(tae))).andExpect(jsonPath("$.items", hasSize(0)));
        mockMvc.perform(get("/api/friends").header(AUTHORIZATION, bearer(mina))).andExpect(jsonPath("$.items", hasSize(0)));
        assertThat(statusOf(id)).isEqualTo("REMOVED");
        request(tae, "민아").andExpect(status().isCreated());
    }

    @Test
    @DisplayName("정상: 친구 목록은 닉네임 순, 칭호가 없으면 title null, 이메일은 응답에 없음")
    void friendListOrder() throws Exception {
        signupAndLogin("b@example.com", "보람");
        signupAndLogin("a@example.com", "가람");
        for (String nickname : new String[]{"보람", "가람", "민아"}) {
            long id = requestId(tae, nickname);
            String token = loginToken(switch (nickname) {
                case "보람" -> "b@example.com";
                case "가람" -> "a@example.com";
                default -> "mina@example.com";
            });
            accept(token, id).andExpect(status().isOk());
        }

        String body = body(mockMvc.perform(get("/api/friends").header(AUTHORIZATION, bearer(tae)))
                .andExpect(jsonPath("$.items[*].user.nickname").value(org.hamcrest.Matchers.contains("가람", "민아", "보람")))
                .andExpect(jsonPath("$.items[0].user.title").doesNotExist())); // 칭호 없음 (기존 테스트와 같은 확인 방식)
        assertThat(body).doesNotContain("@example.com");
    }

    // ───────────── 인증·권한 위반 ─────────────

    @Test
    @DisplayName("인증·권한 위반: 토큰 없이 친구 요청·목록 → 401, 관계 0건")
    void requiresLogin() throws Exception {
        mockMvc.perform(post("/api/friends/requests").contentType(MediaType.APPLICATION_JSON).content(json("nickname", "민아")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/friends")).andExpect(status().isUnauthorized());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM friendships", Integer.class)).isZero();
    }

    @Test
    @DisplayName("인증·권한 위반: 보낸 사람이 자기 요청을 수락·거절 → 403 / 받은 사람이 취소 → 403 / 상태 PENDING 그대로")
    void wrongSideOfRequest() throws Exception {
        long id = requestId(tae, "민아");

        accept(tae, id).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("친구 요청은 받은 사람만 수락할 수 있습니다."));
        reject(tae, id).andExpect(status().isForbidden());
        cancel(mina, id).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("친구 요청은 보낸 사람만 취소할 수 있습니다."));
        assertThat(statusOf(id)).isEqualTo("PENDING");
    }

    @Test
    @DisplayName("인증·권한 위반: 남(수진)이 두 사람의 관계 번호로 수락·거절·취소·삭제 → 모두 403, 상태 그대로 / 없는 번호 → 404")
    void thirdPartyForbidden() throws Exception {
        String sujin = signupAndLogin("sujin@example.com", "수진");
        long pending = requestId(tae, "민아");

        accept(sujin, pending).andExpect(status().isForbidden());
        reject(sujin, pending).andExpect(status().isForbidden());
        cancel(sujin, pending).andExpect(status().isForbidden());
        assertThat(statusOf(pending)).isEqualTo("PENDING");

        accept(mina, pending).andExpect(status().isOk());
        remove(sujin, pending).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("내 친구 요청·친구 관계만 처리할 수 있습니다."));
        assertThat(statusOf(pending)).isEqualTo("ACCEPTED");

        accept(mina, 9999).andExpect(status().isNotFound());
        remove(mina, 9999).andExpect(status().isNotFound());
    }

    // ───────────── 입력·상태 오류 ─────────────

    @Test
    @DisplayName("입력·상태 오류: 닉네임 빈칸 → 400 / 나 자신 → 400 / 없는 닉네임 → 404, 관계 0건")
    void badTarget() throws Exception {
        request(tae, "  ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        request(tae, "태형").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("나 자신에게는 친구 요청을 보낼 수 없습니다."));
        request(tae, "없는사람").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("닉네임이 '없는사람'인 사용자를 찾을 수 없습니다."));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM friendships", Integer.class)).isZero();
    }

    @Test
    @DisplayName("입력·상태 오류: 같은 요청 두 번 → 409 / 상대가 먼저 보낸 상태에서 내가 요청 → 409 '받은 요청에서 수락' 안내 / 친구인데 요청 → 409, 관계 1줄 그대로")
    void duplicateRequests() throws Exception {
        long id = requestId(tae, "민아");

        request(tae, "민아").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("민아님에게 이미 친구 요청을 보냈습니다. 상대가 수락하면 친구가 됩니다."));
        request(mina, "태형").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("태형님이 먼저 친구 요청을 보냈습니다. 받은 요청에서 수락해 주세요."));

        accept(mina, id).andExpect(status().isOk());
        request(mina, "태형").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("태형님과는 이미 친구입니다."));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM friendships", Integer.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("입력·상태 오류: 이미 수락한 요청을 다시 수락·거절 → 409 / 친구인데 보낸 사람이 취소 → 409 / 요청 중인데 삭제 → 409")
    void wrongState() throws Exception {
        long id = requestId(tae, "민아");
        remove(tae, id).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("친구인 사이만 삭제할 수 있습니다."));

        accept(mina, id).andExpect(status().isOk());
        accept(mina, id).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", startsWith("이미 처리된 친구 요청입니다.")));
        reject(mina, id).andExpect(status().isConflict());
        cancel(tae, id).andExpect(status().isConflict());
        assertThat(statusOf(id)).isEqualTo("ACCEPTED");
    }

    // ───────────── 도우미 ─────────────

    private ResultActions request(String token, String nickname) throws Exception {
        return mockMvc.perform(post("/api/friends/requests")
                .header(AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("nickname", nickname)));
    }

    private long requestId(String token, String nickname) throws Exception {
        String body = body(request(token, nickname).andExpect(status().isCreated()));
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions accept(String token, long id) throws Exception {
        return mockMvc.perform(post("/api/friends/requests/{id}/accept", id).header(AUTHORIZATION, bearer(token)));
    }

    private ResultActions reject(String token, long id) throws Exception {
        return mockMvc.perform(post("/api/friends/requests/{id}/reject", id).header(AUTHORIZATION, bearer(token)));
    }

    private ResultActions cancel(String token, long id) throws Exception {
        return mockMvc.perform(post("/api/friends/requests/{id}/cancel", id).header(AUTHORIZATION, bearer(token)));
    }

    private ResultActions remove(String token, long id) throws Exception {
        return mockMvc.perform(delete("/api/friends/{id}", id).header(AUTHORIZATION, bearer(token)));
    }

    private String statusOf(long id) {
        return jdbcTemplate.queryForObject("SELECT status FROM friendships WHERE id = ?", String.class, id);
    }
}
