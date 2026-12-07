package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 앱이 시작될 때 한 번 실행되어 관리자 계정을 준비한다 (ApplicationRunner: 스프링이 준비를 마친 직후 run을 부름).
 * 규칙은 AdminAccountService에 있다. 여기서 바로 처리하지 않는 이유: 같은 클래스 안에서 부른 메서드에는
 * {@code @Transactional}이 적용되지 않아서, 트랜잭션이 필요한 일은 다른 빈(서비스)을 거쳐 부른다.
 */
@Component
@RequiredArgsConstructor
public class AdminAccountInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminAccountInitializer.class);

    private final AdminAccountProperties properties;
    private final AdminAccountService adminAccountService;

    @Override
    public void run(ApplicationArguments args) {
        // 예외가 나면 그대로 던져서 앱 시작을 멈춘다 (로그에 이유가 남음)
        AdminAccountService.Result result = adminAccountService.prepare(properties);
        switch (result) {
            case NOT_CONFIGURED -> log.info("관리자 계정 설정(ADMIN_EMAIL)이 없어 관리자 계정을 준비하지 않았습니다.");
            case CREATED -> log.info("관리자 계정을 만들었습니다: {}", properties.email());
            case PROMOTED -> log.info("기존 회원을 관리자로 지정했습니다: {}", properties.email());
            case ALREADY_ADMIN -> log.info("관리자 계정이 이미 있습니다: {}", properties.email());
        }
    }
}
