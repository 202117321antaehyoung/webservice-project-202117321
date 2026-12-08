package kr.ac.jbnu.ath.webserviceproject202117321.swap;

/**
 * 교환의 두 사람 번호. 교환이 만들어진 뒤에는 바뀌지 않는 값이다.
 * 수락·거절·취소는 이 값을 트랜잭션 밖에서 먼저 읽고, 트랜잭션을 두 사람의 사용자 행 잠금으로 시작한다 (design.md 7-2)
 */
public record SwapParticipants(Long requesterId, Long partnerId) {

    public boolean involves(Long userId) {
        return requesterId.equals(userId) || partnerId.equals(userId);
    }
}
