package kr.ac.jbnu.ath.webserviceproject202117321.support;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.jayway.jsonpath.JsonPath;
import kr.ac.jbnu.ath.webserviceproject202117321.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

/**
 * API 통합 테스트의 공통 부모.
 * 실제 스프링 앱 전체(컨트롤러 → 인터셉터 → 서비스 → H2 DB)를 띄우고 MockMvc로 HTTP 요청을 보낸다.
 * 테스트마다 DB를 비우고 시계를 기본 시각으로 되돌려서, 테스트끼리 서로 영향을 주지 않는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestSupportConfig.class)
public abstract class ApiTestSupport {

    protected static final String PASSWORD = "routine1234";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected MutableClock clock;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    private DbCleaner dbCleaner;

    @BeforeEach
    void resetState() {
        dbCleaner.clean();
        clock.setTo(TestSupportConfig.DEFAULT_NOW);
    }

    protected ResultActions signup(String email, String password, String nickname) throws Exception {
        return mockMvc.perform(post("/api/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("email", email, "password", password, "nickname", nickname)));
    }

    protected ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("email", email, "password", password)));
    }

    /** 가입하고 로그인해서 토큰을 돌려준다 */
    protected String signupAndLogin(String email, String nickname) throws Exception {
        signup(email, PASSWORD, nickname).andExpect(status().isCreated());
        return loginToken(email);
    }

    /** 이미 가입한 사용자로 로그인해서 토큰을 돌려준다 (시계를 2시간 넘게 옮긴 뒤 토큰을 새로 받을 때) */
    protected String loginToken(String email) throws Exception {
        String body = login(email, PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.accessToken");
    }

    protected static String bearer(String token) {
        return "Bearer " + token;
    }

    /** json("a", 1, "b", "x") → {"a":1,"b":"x"} */
    protected static String json(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return JSON.writeValueAsString(map);
    }

    /** Map·List로 만든 요청 본문을 JSON 문자열로 */
    protected static String toJson(Object value) {
        return JSON.writeValueAsString(value);
    }

    /** 응답 본문(UTF-8 문자열) */
    protected static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** 루틴을 등록하고 번호를 돌려준다 (본문은 RoutineFixtures로 만든다) */
    protected long createRoutine(String token, Map<String, Object> routineBody) throws Exception {
        ResultActions result = mockMvc.perform(post("/api/routines")
                        .header(org.springframework.http.HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(routineBody)))
                .andExpect(status().isCreated());
        return ((Number) JsonPath.read(body(result), "$.id")).longValue();
    }

    /** 따라 하기 시작 요청 (결과 검사는 부른 쪽에서) */
    protected ResultActions startTrialRequest(String token, long routineId, LocalDate startDate) throws Exception {
        return mockMvc.perform(post("/api/trials")
                .header(org.springframework.http.HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("routineId", routineId, "startDate", startDate.toString())));
    }

    /** 따라 하기를 시작하고 도전 번호를 돌려준다 */
    protected long startTrial(String token, long routineId, LocalDate startDate) throws Exception {
        ResultActions result = startTrialRequest(token, routineId, startDate).andExpect(status().isCreated());
        return ((Number) JsonPath.read(body(result), "$.trial.id")).longValue();
    }

    /** 테스트 시계 기준 오늘 */
    protected LocalDate today() {
        return LocalDate.now(clock);
    }

    /** 도전의 n일차 할 일을 모두 체크하고 그 일차를 완료한다 (오늘이 n일차여야 함) */
    protected void passDay(String token, long trialId, int dayNo) throws Exception {
        String detail = body(mockMvc.perform(get("/api/trials/{id}", trialId).header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk()));
        List<Number> itemIds = JsonPath.read(detail, "$.days[" + (dayNo - 1) + "].items[*].id");
        for (Number itemId : itemIds) {
            mockMvc.perform(patch("/api/trials/{id}/items/{itemId}", trialId, itemId.longValue())
                            .header(AUTHORIZATION, bearer(token))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json("checked", true)))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/trials/{id}/days/{dayNo}/complete", trialId, dayNo)
                        .header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
    }

    /** 그만두기 요청 (시작 전이면 취소, 시작 후면 중도 포기) */
    protected ResultActions quitTrial(String token, long trialId) throws Exception {
        return mockMvc.perform(post("/api/trials/{id}/quit", trialId).header(AUTHORIZATION, bearer(token)));
    }

    /** 후기·하트 요청 (결과 검사는 부른 쪽에서) */
    protected ResultActions reviewRequest(String token, long trialId, Boolean hearted, String comment) throws Exception {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("hearted", hearted);
        request.put("comment", comment);
        return mockMvc.perform(post("/api/trials/{id}/review", trialId)
                .header(AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(toJson(request)));
    }
}
