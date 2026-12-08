package kr.ac.jbnu.ath.webserviceproject202117321.swap;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SwapRepository extends JpaRepository<Swap, Long> {

    /**
     * 교환의 두 사람 번호만 읽는다 (교환 엔티티를 불러오지 않음).
     * 수락·거절·취소가 트랜잭션을 시작하기 전에, 누구의 사용자 행을 잠글지 알아내려고 쓴다 (design.md 7-2)
     */
    @Query("select new kr.ac.jbnu.ath.webserviceproject202117321.swap.SwapParticipants(s.requesterId, s.partnerId)"
            + " from Swap s where s.id = :id")
    Optional<SwapParticipants> findParticipants(@Param("id") Long id);

    /** 교환 한 건을 잠그고 읽는다 (SELECT … FOR UPDATE). 수락과 취소가 동시에 와도 하나씩 처리된다 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Swap s where s.id = :id")
    Optional<Swap> findByIdForUpdate(@Param("id") Long id);

    /** 두 사람 사이에 진행 중(REQUESTED·ACCEPTED)인 교환을 잠그고 읽는다. active_key = "작은ID:큰ID" */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Swap s where s.activeKey = :activeKey")
    Optional<Swap> findByActiveKeyForUpdate(@Param("activeKey") String activeKey);

    /** 내가 신청했거나 받은 교환 (최근 신청 순) */
    @Query("select s from Swap s where s.requesterId = :userId or s.partnerId = :userId"
            + " order by s.createdAt desc, s.id desc")
    List<Swap> findMine(@Param("userId") Long userId);

    /** 이 루틴이 교환 신청에 쓰인 적이 있는지 (루틴 삭제 규칙: 있으면 실제 삭제 대신 DELETED) */
    @Query("select count(s) > 0 from Swap s where s.requesterRoutineId = :routineId or s.partnerRoutineId = :routineId")
    boolean existsByRoutineId(@Param("routineId") Long routineId);
}
