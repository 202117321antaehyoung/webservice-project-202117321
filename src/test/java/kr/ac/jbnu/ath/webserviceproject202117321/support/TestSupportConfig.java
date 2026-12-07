package kr.ac.jbnu.ath.webserviceproject202117321.support;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import kr.ac.jbnu.ath.webserviceproject202117321.common.config.TimeConfig;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/** 통합 테스트 공통 설정: 고정 시계, DB 비우기, 테스트용 API */
@TestConfiguration(proxyBeanMethods = false)
public class TestSupportConfig {

    /** 테스트 기본 "지금": 2026-12-07(월) 09:00 한국 시간 */
    public static final LocalDateTime DEFAULT_NOW = LocalDateTime.of(2026, 12, 7, 9, 0);

    /** 실제 Clock 대신 이 시계를 주입한다 (@Primary) */
    @Bean
    @Primary
    public MutableClock testClock() {
        return new MutableClock(DEFAULT_NOW, TimeConfig.ZONE);
    }

    @Bean
    public DbCleaner dbCleaner(JdbcTemplate jdbcTemplate) {
        return new DbCleaner(jdbcTemplate);
    }

    @Bean
    public ProbeController probeController() {
        return new ProbeController();
    }

    /** 응답의 한글이 깨지지 않게 테스트 응답을 UTF-8로 읽는다 */
    @Bean
    public MockMvcBuilderCustomizer utf8Response() {
        return builder -> builder.defaultResponseCharacterEncoding(StandardCharsets.UTF_8);
    }
}
