package kr.ac.jbnu.ath.webserviceproject202117321.friend;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * friendships 테이블 (Flyway V5__create_friendships.sql). 두 사람 사이의 관계 한 줄.
 *
 * <p>누가 먼저 요청했든 두 사람 사이에는 한 줄만 있다(pair_key = "작은ID:큰ID" 유니크).
 * 거절·취소·삭제된 뒤 다시 요청하면 새 줄을 만들지 않고 이 줄의 상태를 PENDING으로 되돌린다.
 *
 * <p>"누가 이 행동을 할 수 있는지"(권한)는 서비스가 먼저 검사하고, 여기서는 "지금 상태에서 할 수 있는지"만 본다.
 */
@Entity
@Table(name = "friendships")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Friendship {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 가장 최근에 요청한 사람 */
    @Column(name = "requester_id", nullable = false)
    private Long requesterId;

    /** 가장 최근 요청을 받은 사람 */
    @Column(name = "addressee_id", nullable = false)
    private Long addresseeId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private FriendshipStatus status;

    @Column(name = "pair_key", nullable = false, length = 41)
    private String pairKey;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    /** 수락·거절·취소·삭제한 시각 (요청 중이면 null) */
    @Column(name = "responded_at")
    private LocalDateTime respondedAt;

    /** 처음 요청: 새 관계 줄을 만든다 */
    public static Friendship request(Long requesterId, Long addresseeId, LocalDateTime now) {
        Friendship friendship = new Friendship();
        friendship.pairKey = pairKey(requesterId, addresseeId);
        friendship.requestAgain(requesterId, addresseeId, now);
        return friendship;
    }

    /** 두 사람의 키: 번호가 작은 쪽을 앞에 둬서 누가 요청했든 같은 값이 나온다 */
    public static String pairKey(Long a, Long b) {
        return Math.min(a, b) + ":" + Math.max(a, b);
    }

    /** 거절·취소·삭제된 관계에 다시 요청: 이번에 요청한 사람이 보낸 사람이 된다 */
    public void requestAgain(Long requesterId, Long addresseeId, LocalDateTime now) {
        if (status == FriendshipStatus.PENDING || status == FriendshipStatus.ACCEPTED) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "이미 요청 중이거나 친구인 관계입니다.");
        }
        this.requesterId = requesterId;
        this.addresseeId = addresseeId;
        this.status = FriendshipStatus.PENDING;
        this.requestedAt = now;
        this.respondedAt = null;
    }

    /** 받은 사람이 수락 → 친구 */
    public void accept(LocalDateTime now) {
        respond(FriendshipStatus.ACCEPTED, now);
    }

    /** 받은 사람이 거절 */
    public void reject(LocalDateTime now) {
        respond(FriendshipStatus.REJECTED, now);
    }

    /** 보낸 사람이 요청을 거둠 */
    public void cancel(LocalDateTime now) {
        respond(FriendshipStatus.CANCELED, now);
    }

    /** 친구 삭제 (둘 중 누구나) */
    public void remove(LocalDateTime now) {
        if (status != FriendshipStatus.ACCEPTED) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "친구인 사이만 삭제할 수 있습니다.");
        }
        this.status = FriendshipStatus.REMOVED;
        this.respondedAt = now;
    }

    /** 요청 중(PENDING)일 때만 답할 수 있다 */
    private void respond(FriendshipStatus result, LocalDateTime now) {
        if (status != FriendshipStatus.PENDING) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "이미 처리된 친구 요청입니다. 새로고침 후 다시 확인해 주세요.");
        }
        this.status = result;
        this.respondedAt = now;
    }

    /** 이 관계의 당사자인지 */
    public boolean involves(Long userId) {
        return requesterId.equals(userId) || addresseeId.equals(userId);
    }

    /** 당사자 중 내가 아닌 사람 */
    public Long otherOf(Long userId) {
        return requesterId.equals(userId) ? addresseeId : requesterId;
    }
}
