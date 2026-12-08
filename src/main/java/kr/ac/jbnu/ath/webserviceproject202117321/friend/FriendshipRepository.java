package kr.ac.jbnu.ath.webserviceproject202117321.friend;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FriendshipRepository extends JpaRepository<Friendship, Long> {

    /** 관계 줄을 잠그고 읽는다 (SELECT … FOR UPDATE). 수락과 취소가 동시에 와도 하나씩 처리된다 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Friendship f where f.id = :id")
    Optional<Friendship> findByIdForUpdate(@Param("id") Long id);

    /** 두 사람의 관계 줄을 잠그고 읽는다 (다시 요청할 때) */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Friendship f where f.pairKey = :pairKey")
    Optional<Friendship> findByPairKeyForUpdate(@Param("pairKey") String pairKey);

    Optional<Friendship> findByPairKey(String pairKey);

    /** 받은 요청 (최근 요청 순) */
    List<Friendship> findByAddresseeIdAndStatusOrderByRequestedAtDescIdDesc(Long addresseeId, FriendshipStatus status);

    /** 보낸 요청 (최근 요청 순) */
    List<Friendship> findByRequesterIdAndStatusOrderByRequestedAtDescIdDesc(Long requesterId, FriendshipStatus status);

    /** 내가 들어 있는 친구 관계 (보낸 쪽이든 받은 쪽이든) */
    @Query("""
            select f from Friendship f
            where f.status = kr.ac.jbnu.ath.webserviceproject202117321.friend.FriendshipStatus.ACCEPTED
              and (f.requesterId = :userId or f.addresseeId = :userId)
            """)
    List<Friendship> findFriendsOf(@Param("userId") Long userId);
}
