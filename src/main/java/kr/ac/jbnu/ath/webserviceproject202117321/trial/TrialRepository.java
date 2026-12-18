package kr.ac.jbnu.ath.webserviceproject202117321.trial;

import java.time.LocalDate;
import java.util.Collection;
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

    /**
     * 도전이 어느 루틴의 것인지 번호만 읽는다 (도전 엔티티를 불러오지 않음).
     * 후기 저장은 잠금 순서(사용자 → 루틴 → 도전)를 지키려고, 도전을 잠그기 전에 루틴부터 잠가야 해서 쓴다
     */
    @Query("select t.routineId from Trial t where t.id = :id")
    Optional<Long> findRoutineIdById(@Param("id") Long id);

    /** 내 도전 전체 (최근에 시작한 순) */
    List<Trial> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    /** 끝 처리 대상 찾기: (status = ACTIVE, endDate < 오늘) → DB에는 진행 중인데 마지막 일차의 날짜가 지난 도전 */
    List<Trial> findByUserIdAndStatusAndEndDateBefore(Long userId, TrialStatus status, LocalDate today);

    long countByUserIdAndStatus(Long userId, TrialStatus status);

    boolean existsByUserIdAndRoutineIdAndStatus(Long userId, Long routineId, TrialStatus status);

    /** 교환 한 건의 도전 (수락 뒤 2건) */
    List<Trial> findBySwapId(Long swapId);

    /** 여러 교환의 도전을 한 번에 (내 교환 목록) */
    List<Trial> findBySwapIdIn(Collection<Long> swapIds);

    /** 이 루틴에 도전 기록이 하나라도 있는지 (루틴 삭제 규칙: 있으면 실제 삭제 대신 DELETED) */
    boolean existsByRoutineId(Long routineId);

    /**
     * 이 루틴에 userId가 아닌 사람의 도전 기록이 있는지 (루틴 수정 잠금: 작성자 번호를 넣으면 "다른 사람의 도전 기록").
     * 작성자 자신의 도전(내 루틴 하기)은 공개 숫자에 들어가지 않아서 잠금 이유가 되지 않는다 (12-5)
     */
    boolean existsByRoutineIdAndUserIdNot(Long routineId, Long userId);
}
