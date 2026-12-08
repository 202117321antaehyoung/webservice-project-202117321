package kr.ac.jbnu.ath.webserviceproject202117321.friend.dto;

import java.util.List;

/** 친구 목록 (닉네임 순) */
public record FriendListResponse(List<FriendshipResponse> items) {
}
