package kr.ac.jbnu.ath.webserviceproject202117321.review.dto;

/** 후기를 쓴 사람: 닉네임과 칭호(없으면 null). 이메일은 내보내지 않는다 */
public record ReviewerResponse(Long id, String nickname, String title) {
}
