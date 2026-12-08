package kr.ac.jbnu.ath.webserviceproject202117321.friend.dto;

import java.time.LocalDateTime;

import kr.ac.jbnu.ath.webserviceproject202117321.friend.FriendshipStatus;

/**
 * 관계 한 줄을 "나" 기준으로 본 모습.
 *
 * @param id        관계 번호 (수락·거절·취소·삭제에 씀)
 * @param direction 내가 보낸 요청이면 SENT, 받은 요청이면 RECEIVED (친구가 된 뒤에도 마지막 요청 방향이 남음)
 * @param user      상대
 */
public record FriendshipResponse(Long id, FriendshipStatus status, Direction direction, FriendUserResponse user,
                                 LocalDateTime requestedAt, LocalDateTime respondedAt) {

    public enum Direction {
        SENT, RECEIVED
    }
}
