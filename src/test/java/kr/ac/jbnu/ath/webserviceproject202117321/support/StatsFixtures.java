package kr.ac.jbnu.ath.webserviceproject202117321.support;

import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

/**
 * 통계 테스트용 기록을 SQL로 바로 넣는 도우미 (테스트 전용).
 * 끝난 도전 10건·20건 같은 기록을 API로 만들려면 며칠씩 시계를 옮겨야 해서, 결과만 DB에 넣고 통계를 확인한다.
 * 도전을 만드는 과정 자체(시작·체크·완료)는 TrialApiTest·ReviewApiTest가 API로 확인한다.
 */
public class StatsFixtures {

    private final JdbcTemplate jdbc;

    public StatsFixtures(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 로그인하지 않는 사용자 (통계에 숫자만 보태는 사람) */
    public long user(String nickname) {
        return insert("""
                INSERT INTO users (email, password_hash, nickname, role, created_at)
                VALUES (?, 'not-a-real-hash', ?, 'USER', ?)
                """, nickname.toLowerCase() + "@fixture.test", nickname, LocalDateTime.of(2026, 12, 1, 0, 0));
    }

    /**
     * 도전 한 건. 일차 기록(trial_days)은 넣지 않는다 (일차별 달성률을 볼 때만 day()로 따로 넣음).
     *
     * @param status  ACTIVE·COMPLETED·QUIT·CANCELED
     * @param endedAt 끝난 시각 (ACTIVE면 null)
     */
    public long trial(long userId, long routineId, long ownerId, String scope, String status, LocalDate startDate,
                      int durationDays, int workDays, int doneDays, LocalDateTime endedAt) {
        String activeKey = "ACTIVE".equals(status) ? userId + ":" + routineId : null;
        return insert("""
                INSERT INTO trials (user_id, routine_id, routine_owner_id, mode, scope, category, routine_title,
                                    duration_days, start_date, end_date, work_days, done_days, status, active_key,
                                    version, ended_at, created_at)
                VALUES (?, ?, ?, 'FOLLOW', ?, 'STUDY', '통계 테스트', ?, ?, ?, ?, ?, ?, ?, 0, ?, ?)
                """, userId, routineId, ownerId, scope, durationDays, startDate,
                startDate.plusDays(durationDays - 1L), workDays, doneDays, status, activeKey, endedAt,
                startDate.atStartOfDay().minusDays(1));
    }

    /** 끝난 FULL 따라 하기 한 건 (완주 또는 중도 포기). 할 일이 있는 일차 = 기간 */
    public long ended(long userId, long routineId, long ownerId, boolean completed, int durationDays, int doneDays) {
        LocalDate start = LocalDate.of(2026, 11, 1);
        LocalDateTime endedAt = start.plusDays(durationDays).atStartOfDay();
        return trial(userId, routineId, ownerId, "FULL", completed ? "COMPLETED" : "QUIT", start,
                durationDays, durationDays, doneDays, endedAt);
    }

    /** 일차 기록 한 행 */
    public void day(long trialId, int dayNo, LocalDate date, boolean done) {
        jdbc.update("INSERT INTO trial_days (trial_id, day_no, day_date, done, done_at) VALUES (?, ?, ?, ?, ?)",
                trialId, dayNo, date, done, done ? date.atTime(21, 0) : null);
    }

    /** 하트를 준 후기 한 건 + 루틴 하트 수 +1 (서비스가 하는 것과 같은 두 가지 저장) */
    public void heart(long trialId, long userId, long routineId, LocalDateTime createdAt) {
        jdbc.update("""
                INSERT INTO reviews (trial_id, reviewer_id, routine_id, hearted, heart_key, comment, created_at)
                VALUES (?, ?, ?, TRUE, ?, '좋아요', ?)
                """, trialId, userId, routineId, userId + ":" + routineId, createdAt);
        jdbc.update("UPDATE routines SET heart_count = heart_count + 1 WHERE id = ?", routineId);
    }

    private long insert(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, new String[]{"id"});
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement;
        }, keyHolder);
        return keyHolder.getKeyAs(Number.class).longValue();
    }
}
