package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import static org.assertj.core.api.Assertions.assertThat;

import kr.ac.jbnu.ath.webserviceproject202117321.support.DbCleaner;
import kr.ac.jbnu.ath.webserviceproject202117321.support.TestSupportConfig;
import kr.ac.jbnu.ath.webserviceproject202117321.user.Role;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import kr.ac.jbnu.ath.webserviceproject202117321.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * 서버의 .env에 ADMIN_* 를 넣고 앱을 시작한 상황을 그대로 만든다.
 * 환경변수 이름(ADMIN_EMAIL 등) → app.admin.* 설정 → 시작 시 AdminAccountInitializer 실행까지 이어지는지 확인한다.
 * (ApiTestSupport를 쓰지 않는 이유: 테스트 전에 DB를 비우면 시작할 때 만든 계정이 지워진다)
 */
@SpringBootTest(properties = {
        "ADMIN_EMAIL=startup-admin@example.com",
        "ADMIN_PASSWORD=startup12345",
        "ADMIN_NICKNAME=시작관리자"
})
@Import(TestSupportConfig.class)
@DisplayName("관리자 계정 준비: 앱 시작과 연결")
class AdminAccountStartupTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DbCleaner dbCleaner;

    @AfterEach
    void cleanUp() {
        dbCleaner.clean(); // 다른 테스트에 관리자 계정이 남지 않게
    }

    @Test
    @DisplayName("정상: 환경변수 ADMIN_EMAIL·ADMIN_PASSWORD·ADMIN_NICKNAME 설정 → 앱 시작 → 관리자 계정이 이미 만들어져 있음")
    void adminIsCreatedOnStartup() {
        User admin = userRepository.findByEmail("startup-admin@example.com").orElseThrow();

        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.getNickname()).isEqualTo("시작관리자");
    }
}
