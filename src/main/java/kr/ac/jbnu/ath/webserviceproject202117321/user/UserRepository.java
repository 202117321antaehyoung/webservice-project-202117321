package kr.ac.jbnu.ath.webserviceproject202117321.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** 닉네임은 대소문자를 구분하지 않고 중복을 검사한다 (운영 DB인 MySQL의 기본 비교 방식과 맞춤) */
    boolean existsByNicknameIgnoreCase(String nickname);
}
