package kr.ac.jbnu.ath.webserviceproject202117321.stats;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 통계를 도전·후기 기록에서 SQL로 센다 (design.md 6장 "루틴"의 시스템 규칙들).
 * 숫자를 따로 저장하지 않으므로 기록과 어긋날 일이 없다. 대신 조회할 때마다 세므로 기록이 아주 많아지면 느려질 수 있다 (14장).
 *
 * <p>공통 규칙
 * <ul>
 *   <li>통계는 루틴 전체(FULL) 도전만 센다. 체험(TASTE)은 빠진다</li>
 *   <li>내 루틴 하기(작성자가 자기 루틴을 한 도전, user_id = routine_owner_id)는 모든 공개 숫자에서 뺀다 (12-5)</li>
 *   <li>사람마다 그 루틴의 최근 도전 1건만 센다 → 같은 루틴을 여러 번 해서 숫자를 움직일 수 없다.
 *       같은 루틴은 한 번에 하나만 진행할 수 있어서 번호(id)가 큰 도전이 최근 도전이다</li>
 *   <li>"끝난 도전" = 완주(COMPLETED)·중도 포기(QUIT), 그리고 DB에는 진행 중(ACTIVE)이지만 마지막 일차의 날짜가 지난 도전(완주로 셈).
 *       취소(CANCELED)는 시작 전에 그만둔 것이라 세지 않는다</li>
 *   <li>여러 루틴·사람의 숫자는 IN (…) + GROUP BY 쿼리 한 번으로 구한다 (목록 20줄마다 따로 묻지 않음)</li>
 * </ul>
 * 같은 트랜잭션 안이면 JPA와 같은 DB 연결을 쓴다.
 */
@Repository
public class StatsRepository {

    /** 오늘 기준으로 끝난 도전인지 (별칭 l의 도전) */
    private static final String ENDED = """
            (l.status IN ('COMPLETED', 'QUIT') OR (l.status = 'ACTIVE' AND l.end_date < :today))""";

    /**
     * 끝난 도전 합계. %s 자리에 묶는 기준(routine_id = 루틴별, routine_owner_id = 작성자별)이 들어간다.
     * 안쪽 쿼리: 루틴·사람마다 최근에 끝난 FULL 도전 1건의 번호 → 바깥 쿼리: 그 도전들을 기준별로 합친다
     */
    private static final String ENDED_SUMS = """
            SELECT t.%1$s AS group_id,
                   COUNT(*) AS ended_count,
                   SUM(CASE WHEN t.status = 'QUIT' THEN 0 ELSE 1 END) AS completed_count,
                   SUM(t.done_days) AS done_days,
                   SUM(t.work_days) AS work_days
            FROM trials t
            WHERE t.id IN (SELECT MAX(l.id) FROM trials l
                           WHERE l.%1$s IN (:ids) AND l.scope = 'FULL' AND l.user_id <> l.routine_owner_id AND %2$s
                           GROUP BY l.routine_id, l.user_id)
            GROUP BY t.%1$s
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public StatsRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ───────────── 루틴별 ─────────────

    /** 루틴별 끝난 도전 합계 (완주율·달성률·검증 배지). 끝난 도전이 없는 루틴은 결과에 없다 */
    public Map<Long, EndedTrials> endedByRoutine(Collection<Long> routineIds, LocalDate today) {
        return endedBy("routine_id", routineIds, today);
    }

    /** 작성자별 끝난 도전 합계: 그 사람의 모든 루틴(삭제한 루틴 포함)에 대한 다른 사람들의 도전을 합친다 */
    public Map<Long, EndedTrials> endedByOwner(Collection<Long> ownerIds, LocalDate today) {
        return endedBy("routine_owner_id", ownerIds, today);
    }

    /** 루틴별 진행 중인 도전 수 (시작 전 예정·체험 포함, 날짜가 지난 도전·내 루틴 하기는 뺌) */
    public Map<Long, Integer> activeCounts(Collection<Long> routineIds, LocalDate today) {
        return countBy("""
                SELECT routine_id AS group_id, COUNT(*) AS cnt FROM trials
                WHERE routine_id IN (:ids) AND status = 'ACTIVE' AND end_date >= :today
                  AND user_id <> routine_owner_id
                GROUP BY routine_id
                """, params(routineIds).addValue("today", today));
    }

    /** 루틴별 since 이후에 받은 하트 수 (이번 주 인기) */
    public Map<Long, Integer> heartsSince(Collection<Long> routineIds, LocalDateTime since) {
        return countBy("""
                SELECT routine_id AS group_id, COUNT(*) AS cnt FROM reviews
                WHERE routine_id IN (:ids) AND hearted = TRUE AND created_at >= :since
                GROUP BY routine_id
                """, params(routineIds).addValue("since", since));
    }

    /**
     * 일차별 달성률. 일차마다 "그 일차를 맞은 사람 수"와 "그중 그 일차를 완료한 사람 수".
     * <ul>
     *   <li>사람마다 이미 시작한(시작일 ≤ 오늘) 최근 FULL 도전 1건, 취소 제외. 진행 중인 도전도 들어간다</li>
     *   <li>맞은 일차 = 날짜가 오늘 이전이거나 오늘인 일차. 중도 포기했으면 포기한 날까지 (포기한 날 포함)</li>
     *   <li>일차 기록(trial_days)은 할 일이 있는 일차에만 있으므로 쉬는 날은 저절로 빠진다</li>
     * </ul>
     *
     * @param dayNo null이면 모든 일차, 값이 있으면 그 일차만
     */
    public List<DayStat> dayStats(long routineId, LocalDate today, Integer dayNo) {
        String sql = """
                SELECT d.day_no,
                       COUNT(*) AS reached,
                       SUM(CASE WHEN d.done = TRUE THEN 1 ELSE 0 END) AS done_count
                FROM trial_days d
                JOIN trials t ON t.id = d.trial_id
                WHERE t.id IN (SELECT MAX(l.id) FROM trials l
                               WHERE l.routine_id = :routineId AND l.scope = 'FULL' AND l.user_id <> l.routine_owner_id
                                 AND l.status <> 'CANCELED' AND l.start_date <= :today
                               GROUP BY l.user_id)
                  AND d.day_date <= :today
                  AND (t.status <> 'QUIT' OR d.day_date <= CAST(t.ended_at AS DATE))
                """ + (dayNo == null ? "" : "  AND d.day_no = :dayNo\n") + """
                GROUP BY d.day_no
                ORDER BY d.day_no
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("routineId", routineId)
                .addValue("today", today)
                .addValue("dayNo", dayNo);
        return jdbc.query(sql, params, (rs, i) ->
                new DayStat(rs.getInt("day_no"), rs.getInt("reached"), rs.getInt("done_count")));
    }

    // ───────────── 사람별 ─────────────

    /**
     * 칭호용: 사람마다 "7일 이상 루틴을 FULL로 완주하고 달성률 80% 이상"인 서로 다른 루틴 수.
     * 같은 루틴을 여러 번 완주해도 COUNT(DISTINCT routine_id)라서 1개로 센다.
     * 내 루틴 하기는 빼고 남의 루틴만 센다 (혼자 만들고 혼자 채워 칭호를 얻지 못하게, 12-5). 하나도 없는 사람은 결과에 없다
     */
    public Map<Long, Integer> titleRoutineCounts(Collection<Long> userIds, LocalDate today) {
        return countBy("""
                SELECT user_id AS group_id, COUNT(DISTINCT routine_id) AS cnt FROM trials
                WHERE user_id IN (:ids) AND scope = 'FULL' AND duration_days >= :minDays
                  AND user_id <> routine_owner_id
                  AND (status = 'COMPLETED' OR (status = 'ACTIVE' AND end_date < :today))
                  AND done_days * 100 >= work_days * :percent
                GROUP BY user_id
                """, params(userIds)
                .addValue("today", today)
                .addValue("minDays", StatsRules.TITLE_MIN_DAYS)
                .addValue("percent", StatsRules.TITLE_PERCENT));
    }

    // ───────────── 공개 목록 ─────────────

    /**
     * 공개 루틴 목록의 한 쪽(page)에 들어갈 루틴 번호를 정렬 순서대로 돌려준다.
     * 끝난 도전 합계와 최근 7일 하트 수를 루틴마다 붙인 뒤(LEFT JOIN) 거르고 정렬한다.
     * 다음 쪽이 있는지 알려고 pageSize + 1개까지 읽는다.
     *
     * <p>정렬 (design.md 6장 "목록")
     * <ul>
     *   <li>new: 새로 올린 순</li>
     *   <li>total / weekly: 하트 수(전체 / 최근 7일) 많은 순 → 같으면 검증된 루틴 먼저 → 달성률을 %로 보여 주는 루틴 먼저
     *       → 보이는 달성률(%) 높은 순 → 새로 올린 순</li>
     * </ul>
     * 비율은 소수 없이 비교한다: "a가 b의 70% 이상" ⇔ a × 100 ≥ b × 70.
     * 보이는 %는 FLOOR(a × 100 / b)로 내림한다 (MySQL의 /는 소수 나눗셈이라 FLOOR로 H2·자바와 같은 값을 만든다).
     */
    public List<Long> publicRoutineIds(PublicRoutineQuery query, LocalDate today, LocalDateTime weekStart) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("today", today)
                .addValue("since", weekStart)
                .addValue("verifiedMin", StatsRules.VERIFIED_ROUTINE_MIN)
                .addValue("verifiedPercent", StatsRules.VERIFIED_PERCENT)
                .addValue("minShown", StatsRules.MIN_SHOWN)
                .addValue("limit", query.pageSize() + 1)
                .addValue("offset", query.page() * query.pageSize());

        // 거르기: 값이 있는 조건만 붙인다 (값은 모두 :이름 자리표시자로 넘겨서 SQL에 직접 이어 붙이지 않음)
        StringBuilder filters = new StringBuilder();
        if (query.category() != null) {
            filters.append(" AND r.category = :category");
            params.addValue("category", query.category());
        }
        if (query.minDays() != null) {
            filters.append(" AND r.duration_days >= :minDays");
            params.addValue("minDays", query.minDays());
        }
        if (query.maxDays() != null) {
            filters.append(" AND r.duration_days <= :maxDays");
            params.addValue("maxDays", query.maxDays());
        }
        if (query.maxMinutes() != null) {
            filters.append(" AND r.daily_minutes <= :maxMinutes");
            params.addValue("maxMinutes", query.maxMinutes());
        }

        String ties = "x.verified DESC, x.shown DESC, x.rate DESC, x.created_at DESC, x.id DESC";
        String order = switch (query.sort()) {
            case "new" -> "x.created_at DESC, x.id DESC";
            case "total" -> "x.heart_count DESC, " + ties;
            case "weekly" -> "x.weekly_hearts DESC, " + ties;
            default -> throw new IllegalArgumentException("unknown sort: " + query.sort());
        };

        String sql = """
                SELECT x.id FROM (
                    SELECT r.id, r.created_at, r.heart_count,
                           COALESCE(w.hearts, 0) AS weekly_hearts,
                           CASE WHEN s.ended_count >= :verifiedMin
                                     AND s.completed_count * 100 >= s.ended_count * :verifiedPercent
                                     AND s.done_days * 100 >= s.work_days * :verifiedPercent
                                THEN 1 ELSE 0 END AS verified,
                           CASE WHEN s.ended_count >= :minShown THEN 1 ELSE 0 END AS shown,
                           CASE WHEN s.ended_count >= :minShown
                                THEN FLOOR(s.done_days * 100 / s.work_days) ELSE 0 END AS rate
                    FROM routines r
                    LEFT JOIN (
                        SELECT t.routine_id,
                               COUNT(*) AS ended_count,
                               SUM(CASE WHEN t.status = 'QUIT' THEN 0 ELSE 1 END) AS completed_count,
                               SUM(t.done_days) AS done_days,
                               SUM(t.work_days) AS work_days
                        FROM trials t
                        WHERE t.id IN (SELECT MAX(l.id) FROM trials l
                                       WHERE l.scope = 'FULL' AND l.user_id <> l.routine_owner_id AND %s
                                       GROUP BY l.routine_id, l.user_id)
                        GROUP BY t.routine_id
                    ) s ON s.routine_id = r.id
                    LEFT JOIN (
                        SELECT routine_id, COUNT(*) AS hearts FROM reviews
                        WHERE hearted = TRUE AND created_at >= :since
                        GROUP BY routine_id
                    ) w ON w.routine_id = r.id
                    WHERE r.status = 'PUBLIC'%s
                ) x
                %s
                ORDER BY %s
                LIMIT :limit OFFSET :offset
                """.formatted(ENDED, filters, query.verifiedOnly() ? "WHERE x.verified = 1" : "", order);
        return jdbc.query(sql, params, (rs, i) -> rs.getLong("id"));
    }

    // ───────────── 공통 ─────────────

    private Map<Long, EndedTrials> endedBy(String column, Collection<Long> ids, LocalDate today) {
        Map<Long, EndedTrials> result = new HashMap<>();
        if (ids.isEmpty()) {
            return result;
        }
        jdbc.query(ENDED_SUMS.formatted(column, ENDED), params(ids).addValue("today", today), rs -> {
            result.put(rs.getLong("group_id"), new EndedTrials(rs.getInt("ended_count"),
                    rs.getInt("completed_count"), rs.getLong("done_days"), rs.getLong("work_days")));
        });
        return result;
    }

    /** "번호 → 개수" 쿼리를 Map으로 (group_id, cnt 열) */
    private Map<Long, Integer> countBy(String sql, MapSqlParameterSource params) {
        Map<Long, Integer> result = new HashMap<>();
        Object ids = params.getValue("ids");
        if (ids instanceof Collection<?> collection && collection.isEmpty()) {
            return result; // IN ()은 SQL 문법 오류라서 빈 목록이면 묻지 않는다
        }
        jdbc.query(sql, params, rs -> {
            result.put(rs.getLong("group_id"), rs.getInt("cnt"));
        });
        return result;
    }

    private static MapSqlParameterSource params(Collection<Long> ids) {
        return new MapSqlParameterSource("ids", ids);
    }
}
