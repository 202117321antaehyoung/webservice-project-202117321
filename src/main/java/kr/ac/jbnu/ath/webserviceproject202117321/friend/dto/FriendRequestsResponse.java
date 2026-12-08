package kr.ac.jbnu.ath.webserviceproject202117321.friend.dto;

import java.util.List;

/** 대기 중인 친구 요청: 받은 것(수락·거절할 것)과 보낸 것(취소할 수 있는 것), 각각 최근 요청 순 */
public record FriendRequestsResponse(List<FriendshipResponse> received, List<FriendshipResponse> sent) {
}
