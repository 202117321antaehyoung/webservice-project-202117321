package kr.ac.jbnu.ath.webserviceproject202117321.common.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TimeConfig {

    /** 서비스의 "오늘"을 정하는 기준 시간대 (design.md 6장: 한국 시간 기준) */
    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    /**
     * 현재 시각은 항상 이 Clock으로 얻는다 (LocalDateTime.now() 대신 LocalDateTime.now(clock)).
     * 테스트에서는 원하는 날짜·시각으로 고정한 Clock으로 바꿔 끼워서, "오늘" 규칙을 매번 같은 결과로 검사한다.
     */
    @Bean
    public Clock clock() {
        return Clock.system(ZONE);
    }
}
