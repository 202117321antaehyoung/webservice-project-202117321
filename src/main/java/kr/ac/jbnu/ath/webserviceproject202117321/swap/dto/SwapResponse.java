package kr.ac.jbnu.ath.webserviceproject202117321.swap.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import kr.ac.jbnu.ath.webserviceproject202117321.friend.dto.FriendUserResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Category;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.SwapStatus;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.SwapType;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialScope;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialStatus;

/**
 * 교환 한 건 (내 쪽에서 본 모습).
 * status는 DB 값이 아니라 오늘 기준 상태다: 시작일이 된 신청은 EXPIRED, 두 도전이 모두 끝난 교환은 ENDED.
 *
 * @param direction      내가 신청했으면 SENT, 받았으면 RECEIVED
 * @param partner        상대 (닉네임·칭호)
 * @param myRoutine      내가 내놓은 루틴 (상대가 해 본다)
 * @param partnerRoutine 상대가 내놓은 루틴 (내가 해 본다)
 * @param myScope        내가 상대 루틴을 하는 범위: 교환 기간이 그 루틴 기간과 같으면 FULL, 짧으면 TASTE(맛보기)
 * @param partnerScope   상대가 내 루틴을 하는 범위
 * @param myTrial        내 도전 (수락 전에는 null)
 * @param partnerTrial   상대 도전. 번호와 체크 내용 없이 상태·달성률만 (수락 전에는 null)
 */
public record SwapResponse(
        Long id,
        SwapType type,
        SwapStatus status,
        String statusLabel,
        Direction direction,
        FriendUserResponse partner,
        Category category,
        String categoryLabel,
        int durationDays,
        LocalDate startDate,
        RoutineRef myRoutine,
        RoutineRef partnerRoutine,
        TrialScope myScope,
        TrialScope partnerScope,
        TrialRef myTrial,
        TrialRef partnerTrial,
        LocalDateTime createdAt,
        LocalDateTime respondedAt
) {

    public enum Direction {
        SENT,
        RECEIVED
    }

    /** 교환에 쓰인 루틴. 지금 제목·기간을 보여 준다 (삭제된 루틴도 행이 남아 있어 제목이 보임) */
    public record RoutineRef(Long id, String title, int durationDays) {
    }

    /** 교환 도전 요약. 상대 도전은 id가 null (상대의 체크리스트는 볼 수 없음) */
    public record TrialRef(Long id, TrialStatus status, String statusLabel, int doneDays, int workDays,
                           int achievementRate) {
    }
}
