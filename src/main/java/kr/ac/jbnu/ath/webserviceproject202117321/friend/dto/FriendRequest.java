package kr.ac.jbnu.ath.webserviceproject202117321.friend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 친구 요청 {nickname}. 닉네임은 대소문자를 구분하지 않고 찾는다 */
public record FriendRequest(
        @NotBlank(message = "친구로 추가할 사람의 닉네임을 입력해 주세요.")
        @Size(max = 12, message = "닉네임은 12자 이하입니다.")
        String nickname
) {
}
