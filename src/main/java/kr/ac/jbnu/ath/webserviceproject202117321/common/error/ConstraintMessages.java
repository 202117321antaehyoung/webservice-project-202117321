package kr.ac.jbnu.ath.webserviceproject202117321.common.error;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;

/**
 * DB 유니크 제약 이름 → 사용자 안내 문구.
 *
 * <p>중복은 서비스에서 먼저 검사하지만, 동시에 들어온 두 요청은 둘 다 검사를 통과할 수 있다.
 * 그때 DB 유니크 제약이 하나만 저장되게 막고(design.md 7-2 "최종 방어선"),
 * 여기서 어떤 제약에 걸렸는지 보고 알맞은 문구를 고른다.
 * 새 유니크 제약을 만들면 여기에 한 줄 추가한다.
 */
final class ConstraintMessages {

    private static final Map<String, String> UNIQUE_MESSAGES = Map.ofEntries(
            // Map.of는 10쌍까지라서 ofEntries를 씀 (M4-1)
            Map.entry("uk_users_email", "이미 가입된 이메일입니다."),
            Map.entry("uk_users_nickname", "이미 사용 중인 닉네임입니다."),
            // 서비스가 순서를 1부터 매기므로 보통은 생기지 않는다. 같은 루틴을 동시에 두 번 고칠 때만 걸릴 수 있음
            Map.entry("uk_routine_items_day_position", "같은 루틴을 동시에 고치는 요청이 있었습니다. 새로고침 후 다시 저장해 주세요."),
            // M3-2 도전. 같은 사람의 시작 요청은 사용자 행 잠금으로 한 줄로 서므로, 아래는 그래도 뚫렸을 때의 최종 방어선
            Map.entry("uk_trials_active_key", "이미 이 루틴에 도전하고 있습니다. 진행 중인 도전이 끝나면 다시 시작할 수 있습니다."),
            Map.entry("uk_trial_days_trial_day", "이미 처리된 일차입니다. 새로고침 후 다시 확인해 주세요."),
            Map.entry("uk_trial_items_day_position", "이미 만들어진 체크리스트입니다. 새로고침 후 다시 확인해 주세요."),
            // M3-3 후기·하트. 같은 사람의 후기 요청은 사용자 행 잠금으로 한 줄로 서므로, 아래는 그래도 뚫렸을 때의 최종 방어선
            Map.entry("uk_reviews_trial", "이미 후기를 남긴 도전입니다."),
            Map.entry("uk_reviews_heart_key", "이 루틴에는 이미 하트를 주었습니다. 하트는 같은 루틴에 한 번만 줄 수 있습니다."),
            // M4-1 친구. 같은 두 사람의 요청은 사용자 행 잠금으로 한 줄로 서므로, 아래는 그래도 뚫렸을 때의 최종 방어선
            Map.entry("uk_friendships_pair_key", "두 사람 사이에 이미 친구 요청이 있습니다. 새로고침 후 다시 확인해 주세요."),
            // M4-2 교환. 같은 두 사람의 교환 요청은 사용자 행 잠금으로 한 줄로 서므로, 아래는 그래도 뚫렸을 때의 최종 방어선
            Map.entry("uk_swaps_active_key", "두 사람 사이에 진행 중인 교환이 이미 있습니다. 새로고침 후 다시 확인해 주세요.")
    );

    private ConstraintMessages() {
    }

    /** 알려진 유니크 제약에 걸린 경우 그 안내 문구를 돌려준다. */
    static Optional<String> find(DataIntegrityViolationException e) {
        String detail = violatedConstraintText(e).toLowerCase(Locale.ROOT);
        return UNIQUE_MESSAGES.entrySet().stream()
                .filter(entry -> detail.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .findFirst();
    }

    /** 유니크 제약 위반인지 (H2: SQLState 23505, MySQL: 오류 번호 1062) */
    static boolean isUniqueViolation(DataIntegrityViolationException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof java.sql.SQLException sql
                    && ("23505".equals(sql.getSQLState()) || sql.getErrorCode() == 1062)) {
                return true;
            }
        }
        return false;
    }

    /** Hibernate가 찾아 둔 제약 이름이 있으면 그것을, 없으면 DB 오류 문장을 쓴다. */
    private static String violatedConstraintText(DataIntegrityViolationException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof org.hibernate.exception.ConstraintViolationException cve
                    && cve.getConstraintName() != null) {
                return cve.getConstraintName();
            }
        }
        String message = e.getMostSpecificCause().getMessage();
        return message == null ? "" : message;
    }
}
