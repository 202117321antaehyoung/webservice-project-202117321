package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import kr.ac.jbnu.ath.webserviceproject202117321.user.User;

/** 루틴 작성자. 이메일은 내보내지 않고 닉네임만 보여 준다 (칭호는 M3-3에서 추가) */
public record OwnerResponse(Long id, String nickname) {

    public static OwnerResponse from(User user) {
        return new OwnerResponse(user.getId(), user.getNickname());
    }
}
