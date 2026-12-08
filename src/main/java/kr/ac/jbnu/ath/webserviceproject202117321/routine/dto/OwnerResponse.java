package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import kr.ac.jbnu.ath.webserviceproject202117321.stats.Title;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;

/**
 * 루틴 작성자. 이메일은 내보내지 않고 닉네임만 보여 준다.
 *
 * @param title    칭호 (없으면 null)
 * @param verified 검증된 작성자인지 (자기 루틴들을 합쳐 끝난 도전 20건 이상, 완주율·달성률 모두 70% 이상)
 */
public record OwnerResponse(Long id, String nickname, String title, boolean verified) {

    public static OwnerResponse of(User user, Title title, boolean verified) {
        return new OwnerResponse(user.getId(), user.getNickname(), Title.labelOf(title), verified);
    }
}
