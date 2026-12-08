package kr.ac.jbnu.ath.webserviceproject202117321.trial;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 일차별 완료 기록(trial_days)을 SQL로 저장·조회한다.
 * 할 일이 있는 일차마다 한 행이고(쉬는 날은 행 없음), 그날 완료하면 done = TRUE가 된다.
 * 날짜가 지났는데 done이 FALSE면 놓친 날이다.
 */
@Repository
public class TrialDayRepository {

    private static final String INSERT = "INSERT INTO trial_days (trial_id, day_no, day_date, done) VALUES (?, ?, ?, FALSE)";
    private static final int[] INSERT_TYPES = {Types.BIGINT, Types.INTEGER, Types.DATE};

    /** 일차 기록 한 행 */
    public record DayRecord(int dayNo, LocalDate dayDate, boolean done, LocalDateTime doneAt) {
    }

    private final JdbcTemplate jdbcTemplate;
    private final NamedParameterJdbcTemplate namedJdbcTemplate;

    public TrialDayRepository(JdbcTemplate jdbcTemplate, NamedParameterJdbcTemplate namedJdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.namedJdbcTemplate = namedJdbcTemplate;
    }

    /** 도전을 시작할 때 할 일이 있는 일차마다 한 행씩 한꺼번에 만든다 (n일차 날짜 = 시작일 + n − 1) */
    public void insertAll(long trialId, LocalDate startDate, List<Integer> workDayNos) {
        List<Object[]> rows = new ArrayList<>(workDayNos.size());
        for (int dayNo : workDayNos) {
            rows.add(new Object[]{trialId, dayNo, startDate.plusDays(dayNo - 1L)});
        }
        jdbcTemplate.batchUpdate(INSERT, rows, INSERT_TYPES);
    }

    /** 한 일차의 기록. 행이 없으면 쉬는 날 */
    public Optional<DayRecord> find(long trialId, int dayNo) {
        return jdbcTemplate.query("""
                        SELECT day_no, day_date, done, done_at FROM trial_days
                        WHERE trial_id = ? AND day_no = ?
                        """,
                (rs, i) -> toRecord(rs), trialId, dayNo).stream().findFirst();
    }

    /** 도전의 모든 일차 기록 (일차 순) */
    public List<DayRecord> findAll(long trialId) {
        return jdbcTemplate.query("""
                        SELECT day_no, day_date, done, done_at FROM trial_days
                        WHERE trial_id = ? ORDER BY day_no
                        """,
                (rs, i) -> toRecord(rs), trialId);
    }

    /**
     * 일차를 완료로 표시한다. "아직 완료 전(done = FALSE)"인 행만 바꾸므로,
     * 같은 일차 완료가 두 번 와도 두 번째는 바뀐 행이 0개다 → 서비스가 409로 돌려준다.
     */
    public int markDone(long trialId, int dayNo, LocalDateTime now) {
        return jdbcTemplate.update("""
                UPDATE trial_days SET done = TRUE, done_at = ?
                WHERE trial_id = ? AND day_no = ? AND done = FALSE
                """, now, trialId, dayNo);
    }

    /**
     * 여러 도전의 "그 날짜 일차를 완료했는지"를 쿼리 한 번으로 구한다 (내 도전 목록의 "오늘 완료" 표시).
     * 결과에 없는 도전은 그날이 쉬는 날이거나 기간 밖이다.
     */
    public Map<Long, Boolean> findDoneOn(Collection<Long> trialIds, LocalDate date) {
        Map<Long, Boolean> result = new HashMap<>();
        if (trialIds.isEmpty()) {
            return result;
        }
        namedJdbcTemplate.query("""
                        SELECT trial_id, done FROM trial_days
                        WHERE trial_id IN (:ids) AND day_date = :date
                        """,
                new MapSqlParameterSource().addValue("ids", trialIds).addValue("date", date),
                rs -> {
                    result.put(rs.getLong("trial_id"), rs.getBoolean("done"));
                });
        return result;
    }

    /** 테스트·확인용: 완료한 일차 기록 수 (도전의 done_days와 항상 같아야 함) */
    public int countDone(long trialId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM trial_days WHERE trial_id = ? AND done = TRUE", Integer.class, trialId);
        return count == null ? 0 : count;
    }

    private static DayRecord toRecord(ResultSet rs) throws SQLException {
        return new DayRecord(rs.getInt("day_no"), rs.getObject("day_date", LocalDate.class),
                rs.getBoolean("done"), rs.getObject("done_at", LocalDateTime.class));
    }
}
