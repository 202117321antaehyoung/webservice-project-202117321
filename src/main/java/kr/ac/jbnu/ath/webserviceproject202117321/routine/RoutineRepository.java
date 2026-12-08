package kr.ac.jbnu.ath.webserviceproject202117321.routine;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoutineRepository extends JpaRepository<Routine, Long> {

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
