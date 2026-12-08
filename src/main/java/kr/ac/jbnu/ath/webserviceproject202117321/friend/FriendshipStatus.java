package kr.ac.jbnu.ath.webserviceproject202117321.friend;

/** 친구 관계 상태 (design.md 5-3). REJECTED·CANCELED·REMOVED에서는 다시 요청해 PENDING이 될 수 있다 */
public enum FriendshipStatus {
    /** 요청을 보내고 상대의 답을 기다리는 중 */
    PENDING,
    /** 친구 */
    ACCEPTED,
    /** 받은 사람이 거절 */
    REJECTED,
    /** 보낸 사람이 요청을 거둠 (M4-1 추가) */
    CANCELED,
    /** 친구였다가 둘 중 한 사람이 삭제 */
    REMOVED
}
