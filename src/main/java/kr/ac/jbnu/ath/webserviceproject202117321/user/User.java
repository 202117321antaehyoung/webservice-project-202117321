package kr.ac.jbnu.ath.webserviceproject202117321.user;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** users 테이블 (Flyway V1__create_users.sql) */
@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA용 기본 생성자. 코드에서는 signUp()으로만 만든다
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 소문자로 바꿔 저장한다 (대소문자만 다른 이메일로 두 번 가입하는 것 방지) */
    @Column(nullable = false, length = 100)
    private String email;

    /** BCrypt 해시. 원래 비밀번호는 어디에도 저장하지 않는다 */
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 20)
    private String nickname;

    // 이름(USER/ADMIN) 그대로 VARCHAR에 저장. @JdbcTypeCode는 MySQL에서 Hibernate가 ENUM 타입 컬럼을 기대하지 않게 명시한 것
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private Role role;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** 회원가입으로 새 사용자를 만든다. 역할은 항상 USER */
    public static User signUp(String email, String passwordHash, String nickname, LocalDateTime now) {
        User user = new User();
        user.email = email;
        user.passwordHash = passwordHash;
        user.nickname = nickname;
        user.role = Role.USER;
        user.createdAt = now;
        return user;
    }

    /** 역할 변경 (관리자 지정·해제). 일반 API로는 호출할 수 없다 */
    public void changeRole(Role role) {
        this.role = role;
    }
}
