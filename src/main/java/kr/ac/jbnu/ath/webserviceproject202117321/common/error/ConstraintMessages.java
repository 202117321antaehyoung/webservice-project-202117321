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

    private static final Map<String, String> UNIQUE_MESSAGES = Map.of(
            "uk_users_email", "이미 가입된 이메일입니다.",
            "uk_users_nickname", "이미 사용 중인 닉네임입니다.",
            // 서비스가 순서를 1부터 매기므로 보통은 생기지 않는다. 같은 루틴을 동시에 두 번 고칠 때만 걸릴 수 있음
            "uk_routine_items_day_position", "같은 루틴을 동시에 고치는 요청이 있었습니다. 새로고침 후 다시 저장해 주세요."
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
