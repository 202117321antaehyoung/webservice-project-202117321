package kr.ac.jbnu.ath.webserviceproject202117321.auth.dto;

import kr.ac.jbnu.ath.webserviceproject202117321.stats.Title;
import kr.ac.jbnu.ath.webserviceproject202117321.user.Role;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;

/**
 * 내 계정 정보 응답. 비밀번호 해시는 절대 내보내지 않는다.
 *
 * @param title 칭호 (없으면 null, M3-3). 저장하지 않고 도전 기록에서 센다
 */
public record UserResponse(Long id, String email, String nickname, Role role, String title) {

    public static UserResponse of(User user, Title title) {
        return new UserResponse(user.getId(), user.getEmail(), user.getNickname(), user.getRole(),
                Title.labelOf(title));
    }
}
