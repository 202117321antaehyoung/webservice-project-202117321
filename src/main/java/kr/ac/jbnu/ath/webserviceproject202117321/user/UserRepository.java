package kr.ac.jbnu.ath.webserviceproject202117321.user;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** 닉네임은 대소문자를 구분하지 않고 중복을 검사한다 (운영 DB인 MySQL의 기본 비교 방식과 맞춤) */
    boolean existsByNicknameIgnoreCase(String nickname);

    /** 닉네임으로 사람 찾기 (친구 요청). 가입 규칙과 같게 대소문자를 구분하지 않는다 */
    Optional<User> findByNicknameIgnoreCase(String nickname);

    /**
     * 사용자 행을 잠그고 읽는다 (SELECT … FOR UPDATE, 비관적 잠금).
     * "동시 도전 10개" 같은 개수 규칙은 유니크 제약으로 막을 수 없어서, 개수를 세기 전에 이 잠금을 먼저 건다.
     * 같은 사람의 시작 요청이 동시에 와도 한 줄로 서서 하나씩 세고 저장한다 (design.md 7-2).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);
}
