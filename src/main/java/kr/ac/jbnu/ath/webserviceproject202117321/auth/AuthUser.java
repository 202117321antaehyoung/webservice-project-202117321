package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import kr.ac.jbnu.ath.webserviceproject202117321.user.Role;

/** 인터셉터가 토큰과 DB를 확인한 뒤 요청에 담아 두는 로그인 사용자 정보 */
public record AuthUser(Long id, String nickname, Role role) {

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
