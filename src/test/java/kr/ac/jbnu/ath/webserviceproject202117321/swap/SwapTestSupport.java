package kr.ac.jbnu.ath.webserviceproject202117321.swap;

import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.everyday;
import static kr.ac.jbnu.ath.webserviceproject202117321.support.RoutineFixtures.routine;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;

import com.jayway.jsonpath.JsonPath;
import kr.ac.jbnu.ath.webserviceproject202117321.support.ApiTestSupport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

/** 교환 테스트 공통 도구: 친구 맺기, 교환 신청·수락·거절·취소, 날짜 넘기기 */
abstract class SwapTestSupport extends ApiTestSupport {

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    /** 운동 분야, 하루 30분, 매일 할 일 1개인 n일 루틴 */
    protected static Map<String, Object> workout(String title, int n) {
        return routine(title, "WORKOUT", 30, everyday(n));
    }

    protected long idOf(String email) {
        return userRepository.findByEmail(email).orElseThrow().getId();
    }

    /** a가 b에게 친구 요청 → b가 수락 */
    protected void makeFriends(String tokenA, String tokenB, String nicknameB) throws Exception {
        String created = body(mockMvc.perform(post("/api/friends/requests")
                        .header(AUTHORIZATION, bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("nickname", nicknameB)))
                .andExpect(status().isCreated()));
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();
        mockMvc.perform(post("/api/friends/requests/{id}/accept", id).header(AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk());
    }

    /** 교환 신청 요청 (결과 검사는 부른 쪽에서) */
    protected ResultActions swapRequest(String token, long partnerId, long myRoutineId, long partnerRoutineId,
                                        int durationDays, LocalDate startDate) throws Exception {
        return mockMvc.perform(post("/api/swaps")
                .header(AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("partnerId", partnerId, "myRoutineId", myRoutineId, "partnerRoutineId", partnerRoutineId,
                        "durationDays", durationDays, "startDate", startDate.toString())));
    }

    /** 교환을 신청하고 번호를 돌려준다 */
    protected long requestSwap(String token, long partnerId, long myRoutineId, long partnerRoutineId,
                               int durationDays, LocalDate startDate) throws Exception {
        String created = body(swapRequest(token, partnerId, myRoutineId, partnerRoutineId, durationDays, startDate)
                .andExpect(status().isCreated()));
        return ((Number) JsonPath.read(created, "$.id")).longValue();
    }

    /** 수락·거절·취소 (action = accept / reject / cancel) */
    protected ResultActions swapAction(String token, long swapId, String action) throws Exception {
        return mockMvc.perform(post("/api/swaps/{id}/" + action, swapId).header(AUTHORIZATION, bearer(token)));
    }

    protected ResultActions mySwaps(String token) throws Exception {
        return mockMvc.perform(get("/api/me/swaps").header(AUTHORIZATION, bearer(token)));
    }

    /** 수락 응답에서 내 도전 번호 */
    protected long myTrialIdOf(ResultActions accepted) throws Exception {
        return ((Number) JsonPath.read(body(accepted), "$.myTrial.id")).longValue();
    }

    /** 그 사람의 이 교환 도전 번호 */
    protected long trialIdOf(long swapId, long userId) {
        return jdbcTemplate.queryForObject("SELECT id FROM trials WHERE swap_id = ? AND user_id = ?", Long.class,
                swapId, userId);
    }

    /** 시계를 하루 넘긴다 (토큰 유효 시간이 2시간이라 넘긴 뒤에는 다시 로그인해야 함) */
    protected void nextDay() {
        clock.advance(Duration.ofDays(1));
    }

    protected String swapStatusInDb(long swapId) {
        return jdbcTemplate.queryForObject("SELECT status FROM swaps WHERE id = ?", String.class, swapId);
    }

    protected int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
