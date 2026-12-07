package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 관리자 계정 설정 (application.properties의 app.admin.*, 서버에서는 .env의 ADMIN_EMAIL·ADMIN_PASSWORD·ADMIN_NICKNAME).
 * 회원가입 API는 항상 USER만 만들기 때문에, 관리자는 서버 설정으로만 만들 수 있다.
 *
 * @param email    관리자 이메일. 비어 있으면(로컬·테스트 기본값) 관리자 계정을 준비하지 않는다
 * @param password 새로 만들 때의 비밀번호, 또는 이미 있는 일반 회원 계정의 비밀번호(본인 확인용)
 * @param nickname 새로 만들 때의 닉네임
 */
@ConfigurationProperties(prefix = "app.admin")
public record AdminAccountProperties(String email, String password, String nickname) {

    /** ADMIN_EMAIL이 채워져 있는지 */
    public boolean configured() {
        return email != null && !email.isBlank();
    }

    /** 로그 등에 비밀번호가 찍히지 않도록 가린다 */
    @Override
    public String toString() {
        return "AdminAccountProperties[email=" + email + ", nickname=" + nickname + ", password=****]";
    }
}
