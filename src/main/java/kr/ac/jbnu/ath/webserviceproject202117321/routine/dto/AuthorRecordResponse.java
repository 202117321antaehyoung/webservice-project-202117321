package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import kr.ac.jbnu.ath.webserviceproject202117321.stats.EndedTrials;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsRules;

/**
 * 작성자 기록: 그 사람의 모든 루틴(삭제한 루틴 포함)에 다른 사람들이 도전해 끝난 기록을 합친 것.
 * 완주율·달성률은 끝난 도전이 5건 이상일 때만 %로 (그 전에는 null)
 */
public record AuthorRecordResponse(int endedCount, int completedCount, Integer completionRate,
                                   Integer achievementRate, boolean verified) {

    public static AuthorRecordResponse from(EndedTrials record) {
        return new AuthorRecordResponse(record.endedCount(), record.completedCount(), record.completionRate(),
                record.achievementRate(), record.verified(StatsRules.VERIFIED_AUTHOR_MIN));
    }
}
