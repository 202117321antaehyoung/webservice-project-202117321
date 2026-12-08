package kr.ac.jbnu.ath.webserviceproject202117321.review;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * 후기(reviews)를 SQL로 저장·조회하고, 하트를 주면 루틴의 하트 수를 올린다.
 * 같은 트랜잭션 안이면 JPA와 같은 DB 연결을 쓰므로, 후기 저장과 하트 수 증가는 함께 저장되거나 함께 되돌려진다.
 */
@Repository
public class ReviewRepository {

    /** 내 후기 (도전 상세에 보여 줌) */
    public record MyReview(long id, boolean hearted, String comment, LocalDateTime createdAt) {
    }

    /** 후기 목록 한 줄: 후기 + 쓴 사람 닉네임 + 그 도전의 기록(달성률·맛보기 여부) */
    public record ReviewRow(long id, long reviewerId, String nickname, boolean hearted, String comment,
                            LocalDateTime createdAt, String scope, int durationDays, int doneDays, int workDays) {
    }

    private final NamedParameterJdbcTemplate jdbc;

    public ReviewRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 후기 한 건 저장. 새 번호를 돌려준다.
     * heartKey는 하트를 줄 때만 "사용자ID:루틴ID", 아니면 null → DB 유니크 제약(uk_reviews_heart_key)이
     * 같은 루틴에 두 번째 하트를 막는 최종 방어선이 된다. 도전 하나에 후기 둘은 uk_reviews_trial이 막는다.
     */
    public long insert(long trialId, long reviewerId, long routineId, boolean hearted, String heartKey,
                       String comment, LocalDateTime now) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update("""
                        INSERT INTO reviews (trial_id, reviewer_id, routine_id, hearted, heart_key, comment, created_at)
                        VALUES (:trialId, :reviewerId, :routineId, :hearted, :heartKey, :comment, :now)
                        """,
                new MapSqlParameterSource()
                        .addValue("trialId", trialId)
                        .addValue("reviewerId", reviewerId)
                        .addValue("routineId", routineId)
                        .addValue("hearted", hearted)
                        .addValue("heartKey", heartKey, java.sql.Types.VARCHAR)
                        .addValue("comment", comment)
                        .addValue("now", now),
                keyHolder, new String[]{"id"});
        return keyHolder.getKeyAs(Number.class).longValue();
    }

    /**
     * 루틴의 하트 수 +1. "읽고 → 더하고 → 저장"이 아니라 UPDATE 한 문장으로 올려서,
     * 여러 사람이 동시에 하트를 줘도 숫자가 빠지지 않는다 (DB가 행을 잠그고 차례로 더함).
     */
    public int addHeart(long routineId) {
        return jdbc.update("UPDATE routines SET heart_count = heart_count + 1 WHERE id = :id",
                new MapSqlParameterSource("id", routineId));
    }

    public boolean existsByTrialId(long trialId) {
        return exists("SELECT COUNT(*) FROM reviews WHERE trial_id = :value", trialId);
    }

    /** 이 사람이 이 루틴에 이미 하트를 줬는지 (heart_key = "사용자ID:루틴ID") */
    public boolean existsHeart(String heartKey) {
        return exists("SELECT COUNT(*) FROM reviews WHERE heart_key = :value", heartKey);
    }

    public Optional<MyReview> findByTrialId(long trialId) {
        return jdbc.query("""
                        SELECT id, hearted, comment, created_at FROM reviews WHERE trial_id = :trialId
                        """,
                new MapSqlParameterSource("trialId", trialId),
                (rs, i) -> new MyReview(rs.getLong("id"), rs.getBoolean("hearted"), rs.getString("comment"),
                        rs.getObject("created_at", LocalDateTime.class)))
                .stream().findFirst();
    }

    /** 루틴의 후기 목록 한 쪽 (최신순). 다음 쪽 확인용으로 limit을 하나 크게 넘긴다 */
    public List<ReviewRow> findPage(long routineId, int limit, int offset) {
        return jdbc.query("""
                        SELECT v.id, v.reviewer_id, u.nickname, v.hearted, v.comment, v.created_at,
                               t.scope, t.duration_days, t.done_days, t.work_days
                        FROM reviews v
                        JOIN users u ON u.id = v.reviewer_id
                        JOIN trials t ON t.id = v.trial_id
                        WHERE v.routine_id = :routineId
                        ORDER BY v.created_at DESC, v.id DESC
                        LIMIT :limit OFFSET :offset
                        """,
                new MapSqlParameterSource()
                        .addValue("routineId", routineId)
                        .addValue("limit", limit)
                        .addValue("offset", offset),
                (rs, i) -> new ReviewRow(rs.getLong("id"), rs.getLong("reviewer_id"), rs.getString("nickname"),
                        rs.getBoolean("hearted"), rs.getString("comment"),
                        rs.getObject("created_at", LocalDateTime.class), rs.getString("scope"),
                        rs.getInt("duration_days"), rs.getInt("done_days"), rs.getInt("work_days")));
    }

    /** 테스트·확인용: 루틴에 하트를 준 후기 수 (루틴의 heart_count와 항상 같아야 함) */
    public int countHearted(long routineId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM reviews WHERE routine_id = :id AND hearted = TRUE",
                new MapSqlParameterSource("id", routineId), Integer.class);
        return count == null ? 0 : count;
    }

    private boolean exists(String sql, Object value) {
        Integer count = jdbc.queryForObject(sql, new MapSqlParameterSource("value", value), Integer.class);
        return count != null && count > 0;
    }
}
