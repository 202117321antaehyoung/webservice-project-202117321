package kr.ac.jbnu.ath.webserviceproject202117321.friend.dto;

/** 관계의 상대: 닉네임과 칭호(없으면 null). 이메일은 내보내지 않는다 */
public record FriendUserResponse(Long id, String nickname, String title) {
}
