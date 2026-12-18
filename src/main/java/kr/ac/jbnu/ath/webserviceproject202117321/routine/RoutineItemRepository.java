package kr.ac.jbnu.ath.webserviceproject202117321.routine;

import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineDraft.DayPlan;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineDraft.PlanItem;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 일차별 할 일(routine_items)을 SQL로 저장·조회한다.
 *
 * <p>365일 루틴이면 할 일이 최대 5,475개라서, JPA 엔티티로 한 줄씩 저장하지 않고
 * JDBC 일괄 저장(batchUpdate)으로 한 번에 보낸다.
 * JdbcTemplate은 서비스의 @Transactional과 같은 DB 연결을 쓰므로, 루틴 저장과 한 트랜잭션으로 묶인다.
 */
@Repository
public class RoutineItemRepository {

    private static final String INSERT = """
            INSERT INTO routine_items (routine_id, day_no, position, content, minutes)
            VALUES (?, ?, ?, ?, ?)
            """;

    // 각 ? 자리의 SQL 타입. minutes는 걸리는 시간(분)이고, 새로 저장하는 할 일은 RoutineDraft가 1~600분을 확인했다
    private static final int[] INSERT_TYPES = {Types.BIGINT, Types.INTEGER, Types.INTEGER, Types.VARCHAR, Types.INTEGER};

    private final JdbcTemplate jdbcTemplate;

    public RoutineItemRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 모든 일차의 할 일을 한꺼번에 저장한다 (쉬는 날은 저장할 행이 없음) */
    public void insertAll(long routineId, List<DayPlan> days) {
        List<Object[]> rows = new ArrayList<>();
        for (DayPlan day : days) {
            for (PlanItem item : day.items()) {
                rows.add(new Object[]{routineId, day.dayNo(), item.position(), item.content(), item.minutes()});
            }
        }
        jdbcTemplate.batchUpdate(INSERT, rows, INSERT_TYPES);
    }

    public void deleteByRoutineId(long routineId) {
        jdbcTemplate.update("DELETE FROM routine_items WHERE routine_id = ?", routineId);
    }

    /** 1일차부터 기간까지 일차별 할 일. 행이 없는 일차는 쉬는 날로 채운다 */
    public List<DayPlan> findDays(long routineId, int durationDays) {
        List<List<PlanItem>> itemsByDay = new ArrayList<>(durationDays);
        for (int i = 0; i < durationDays; i++) {
            itemsByDay.add(new ArrayList<>());
        }
        jdbcTemplate.query("""
                        SELECT day_no, position, content, minutes FROM routine_items
                        WHERE routine_id = ? ORDER BY day_no, position
                        """,
                rs -> {
                    int dayNo = rs.getInt("day_no");
                    if (dayNo >= 1 && dayNo <= durationDays) {
                        // getObject(…, Integer.class): 12/8 전에 만든 할 일은 시간이 NULL → 0이 아니라 null로 읽는다
                        itemsByDay.get(dayNo - 1).add(new PlanItem(rs.getInt("position"),
                                rs.getString("content"), rs.getObject("minutes", Integer.class)));
                    }
                },
                routineId);

        List<DayPlan> days = new ArrayList<>(durationDays);
        for (int i = 0; i < durationDays; i++) {
            days.add(new DayPlan(i + 1, List.copyOf(itemsByDay.get(i))));
        }
        return days;
    }

    /** 1일차 ~ lastDayNo일차 중 할 일이 있는 일차 번호 (쉬는 날은 빠짐). 도전의 일차 기록을 만들 때 쓴다 */
    public List<Integer> findWorkDayNos(long routineId, int lastDayNo) {
        return jdbcTemplate.queryForList("""
                SELECT DISTINCT day_no FROM routine_items
                WHERE routine_id = ? AND day_no <= ? ORDER BY day_no
                """, Integer.class, routineId, lastDayNo);
    }

    /** 테스트·확인용: 루틴의 할 일 개수 */
    public int countByRoutineId(long routineId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM routine_items WHERE routine_id = ?", Integer.class, routineId);
        return count == null ? 0 : count;
    }
}
