package kr.ac.jbnu.ath.webserviceproject202117321.swap;

/**
 * 교환 상태 (design.md 5-2).
 * EXPIRED·ENDED는 날짜와 두 도전의 상태로 계산해서 바로 보여 주고, DB에는 그 두 사람의 다음 교환 신청 때 저장한다 (M4-2).
 */
public enum SwapStatus {
    /** 신청하고 상대의 답을 기다리는 중 */
    REQUESTED,
    /** 상대가 수락해서 도전 2건이 생김 (시작 전·진행 중) */
    ACCEPTED,
    /** 받은 사람이 거절 */
    REJECTED,
    /** 신청자가 신청을 거두거나, 시작 전에 둘 중 한 사람이 확정 교환을 취소 */
    CANCELED,
    /** 답을 받지 못한 채 시작일이 됨 */
    EXPIRED,
    /** 두 도전이 모두 끝남 (완주·맛보기 완료·중도 포기) */
    ENDED
}
