package kr.ac.jbnu.ath.webserviceproject202117321.support;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 테스트마다 DB를 빈 상태로 되돌린다 (H2 전용 SQL).
 * Flyway 기록 테이블을 뺀 모든 테이블을 비우므로, 이후 단계에서 테이블이 늘어나도 고칠 필요가 없다.
 */
public class DbCleaner {

    private final JdbcTemplate jdbcTemplate;

    public DbCleaner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void clean() {
        List<String> tables = jdbcTemplate.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE LOWER(table_schema) = 'public'
                  AND table_type = 'BASE TABLE'
                  AND LOWER(table_name) <> 'flyway_schema_history'
                """, String.class);
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");
        try {
            for (String table : tables) {
                jdbcTemplate.execute("TRUNCATE TABLE " + table + " RESTART IDENTITY");
            }
        } finally {
            jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY TRUE");
        }
    }
}
