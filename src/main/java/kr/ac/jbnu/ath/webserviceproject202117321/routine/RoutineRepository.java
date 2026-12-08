package kr.ac.jbnu.ath.webserviceproject202117321.routine;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoutineRepository extends JpaRepository<Routine, Long> {

    /**
     * 루틴을 바꾸는 요청(수정·공개 전환·삭제)은 루틴 행을 잠그고 시작한다 (SELECT … FOR UPDATE).
     * 그 사이에 따라 하기 시작이 끼어들어 "도전 기록이 없다"는 검사가 틀어지는 것을 막는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Routine r where r.id = :id")
    Optional<Routine> findByIdForUpdate(@Param("id") Long id);

    /**
     * 따라 하기 시작은 루틴 행을 "읽기 잠금"으로 읽는다 (MySQL: SELECT … FOR SHARE).
     * 여러 사람이 같은 루틴을 동시에 시작하는 것은 서로 막지 않고, 작성자의 수정·삭제와는 차례로 처리된다.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select r from Routine r where r.id = :id")
    Optional<Routine> findByIdForShare(@Param("id") Long id);

    /**
     * 공개 목록 검색. 거르기 값이 null이면 그 조건은 쓰지 않는다.
     * 작성자(owner)를 함께 읽어서(join fetch) 루틴마다 작성자를 따로 조회하지 않게 한다.
     * 정렬은 pageable에 담아 넘긴다 (새 루틴 순 / 하트 순).
     */
    @Query("""
            select r from Routine r join fetch r.owner
            where r.status = :status
              and (:category is null or r.category = :category)
              and (:minDays is null or r.durationDays >= :minDays)
              and (:maxDays is null or r.durationDays <= :maxDays)
              and (:maxMinutes is null or r.dailyMinutes <= :maxMinutes)
            """)
    Slice<Routine> search(@Param("status") RoutineStatus status,
                          @Param("category") Category category,
                          @Param("minDays") Integer minDays,
                          @Param("maxDays") Integer maxDays,
                          @Param("maxMinutes") Integer maxMinutes,
                          Pageable pageable);

    /** 한 사람의 루틴 중 주어진 상태인 것 (새로 만든 순) */
    @Query("""
            select r from Routine r join fetch r.owner
            where r.owner.id = :ownerId and r.status in :statuses
            order by r.createdAt desc, r.id desc
            """)
    List<Routine> findByOwner(@Param("ownerId") Long ownerId,
                              @Param("statuses") Collection<RoutineStatus> statuses);
}
