package kr.ac.jbnu.ath.webserviceproject202117321.support;

import java.util.Map;

import kr.ac.jbnu.ath.webserviceproject202117321.auth.AdminOnly;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.LoginUser;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.PublicApi;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 테스트에서만 쓰는 API. 인터셉터 규칙(공개 / 로그인 필요 / 관리자 전용)을 실제 기능과 따로 검사하려고 만든 것.
 * 관리자 기능(루틴 숨김)은 M5에서 생기므로, 그 전에도 관리자 검사가 동작하는지 여기서 확인한다.
 * {@code @TestComponent}: 자동 스캔에서는 빠지고, TestSupportConfig를 가져온 테스트에만 등록된다.
 */
@TestComponent
@RestController
@RequestMapping("/api/test-probe")
public class ProbeController {

    @PublicApi
    @GetMapping("/public")
    public Map<String, Object> publicApi(@LoginUser(required = false) AuthUser user) {
        return Map.of("loggedIn", user != null);
    }

    @GetMapping("/member")
    public Map<String, Object> member(@LoginUser AuthUser user) {
        return Map.of("userId", user.id());
    }

    @AdminOnly
    @GetMapping("/admin")
    public Map<String, Object> admin(@LoginUser AuthUser user) {
        return Map.of("admin", true);
    }
}
