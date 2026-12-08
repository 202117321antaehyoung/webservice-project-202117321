package kr.ac.jbnu.ath.webserviceproject202117321.trial;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 도전의 체크리스트(trial_items)를 SQL로 저장·조회한다.
 * 시작하는 순간 루틴의 할 일을 복사(스냅샷)해 두므로, 작성자가 나중에 루틴을 고쳐도 내 체크리스트는 그대로다.
 */
@Repository
public class TrialItemRepository {

    /** 체크리스트 한 줄 */
    public record ItemRecord(long id, int dayNo, int position, LocalTime startTime, String content, boolean checked) {
    }

    /** 한 일차의 할 일 수와 체크한 수 */
    public record DayCount(int total, int checked) {
    }

    private final JdbcTemplate jdbcTemplate;

    public TrialItemRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 스냅샷: 루틴의 1일차 ~ lastDayNo일차 할 일을 체크리스트로 복사한다.
     * INSERT … SELECT 한 문장이라서 최대 365일 × 15개도 DB 안에서 한 번에 복사된다 (자바로 읽어 왔다가 다시 보내지 않음).
     * 따라 하기는 모든 일차, 교환(M4)은 앞 N일만 복사한다. 복사한 줄 수를 돌려준다.
     */
    public int copyFromRoutine(long trialId, long routineId, int lastDayNo) {
        return jdbcTemplate.update("""
                INSERT INTO trial_items (trial_id, day_no, position, start_time, content, checked)
                SELECT ?, day_no, position, start_time, content, FALSE
                FROM routine_items
                WHERE routine_id = ? AND day_no <= ?
                """, trialId, routineId, lastDayNo);
    }

    /** 도전의 모든 할 일 (일차 → 순서대로) */
    public List<ItemRecord> findAll(long trialId) {
        return jdbcTemplate.query("""
                        SELECT id, day_no, position, start_time, content, checked FROM trial_items
                        WHERE trial_id = ? ORDER BY day_no, position
                        """,
                (rs, i) -> toRecord(rs), trialId);
    }

    /** 이 도전의 할 일 하나. 다른 도전의 할 일 번호를 넣으면 찾지 못한다(빈 값) */
    public Optional<ItemRecord> find(long trialId, long itemId) {
        return jdbcTemplate.query("""
                        SELECT id, day_no, position, start_time, content, checked FROM trial_items
                        WHERE id = ? AND trial_id = ?
                        """,
                (rs, i) -> toRecord(rs), itemId, trialId).stream().findFirst();
    }

    /** 체크·해제. 해제하면 체크한 시각도 지운다 */
    public void updateChecked(long itemId, boolean checked, LocalDateTime now) {
        // 시각 자리에 null이 들어갈 수 있어서 각 ? 의 SQL 타입을 함께 알려 준다
        jdbcTemplate.update("UPDATE trial_items SET checked = ?, checked_at = ? WHERE id = ?",
                new Object[]{checked, checked ? now : null, itemId},
                new int[]{Types.BOOLEAN, Types.TIMESTAMP, Types.BIGINT});
    }

    /** 한 일차의 할 일 수와 체크한 수 (일차 완료 70% 검사에 씀) */
    public DayCount countDay(long trialId, int dayNo) {
        return jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) AS total,
                               COALESCE(SUM(CASE WHEN checked THEN 1 ELSE 0 END), 0) AS checked_count
                        FROM trial_items WHERE trial_id = ? AND day_no = ?
                        """,
                (rs, i) -> new DayCount(rs.getInt("total"), rs.getInt("checked_count")), trialId, dayNo);
    }

    private static ItemRecord toRecord(ResultSet rs) throws SQLException {
        return new ItemRecord(rs.getLong("id"), rs.getInt("day_no"), rs.getInt("position"),
                rs.getObject("start_time", LocalTime.class), rs.getString("content"), rs.getBoolean("checked"));
    }
}
