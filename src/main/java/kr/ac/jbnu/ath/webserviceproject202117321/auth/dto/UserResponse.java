package kr.ac.jbnu.ath.webserviceproject202117321.auth.dto;

import kr.ac.jbnu.ath.webserviceproject202117321.user.Role;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;

/** 내 계정 정보 응답. 비밀번호 해시는 절대 내보내지 않는다 */
public record UserResponse(Long id, String email, String nickname, Role role) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getNickname(), user.getRole());
    }
}
