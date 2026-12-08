package kr.ac.jbnu.ath.webserviceproject202117321.trial;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TrialRepository extends JpaRepository<Trial, Long> {

    /**
     * 도전 한 건을 잠그고 읽는다 (SELECT … FOR UPDATE, 비관적 잠금).
     * 같은 도전에 체크·일차 완료·그만두기가 동시에 와도 한 줄로 서서 하나씩 처리된다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trial t where t.id = :id")
    Optional<Trial> findByIdForUpdate(@Param("id") Long id);

    /** 내 도전 전체 (최근에 시작한 순) */
    List<Trial> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    /** 끝 처리 대상 찾기: (status = ACTIVE, endDate < 오늘) → DB에는 진행 중인데 마지막 일차의 날짜가 지난 도전 */
    List<Trial> findByUserIdAndStatusAndEndDateBefore(Long userId, TrialStatus status, LocalDate today);

    long countByUserIdAndStatus(Long userId, TrialStatus status);

    boolean existsByUserIdAndRoutineIdAndStatus(Long userId, Long routineId, TrialStatus status);

    /** 이 루틴에 도전 기록이 하나라도 있는지 (루틴 삭제·수정 규칙에 씀) */
    boolean existsByRoutineId(Long routineId);
}
