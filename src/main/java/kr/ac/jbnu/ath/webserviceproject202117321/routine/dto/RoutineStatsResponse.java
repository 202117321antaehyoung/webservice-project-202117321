package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import kr.ac.jbnu.ath.webserviceproject202117321.stats.EndedTrials;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.RoutineStats;

/**
 * 루틴 통계 (목록·상세). 저장된 값이 아니라 도전·후기 기록에서 센 값이다.
 *
 * @param activeCount      진행 중인 도전 수 (시작 전 예정 포함)
 * @param endedCount       끝난 도전 수 (완주 + 중도 포기, FULL만, 사람마다 최근 1건)
 * @param completedCount   그중 완주 수
 * @param completionRate   완주율(%). 끝난 도전이 5건 미만이면 null → 화면은 건수만 보여 줌
 * @param achievementRate  달성률(%). 끝난 도전이 5건 미만이면 null
 * @param verified         검증된 루틴 (끝난 도전 10건 이상 + 완주율·달성률 모두 70% 이상)
 * @param weeklyHeartCount 최근 7일 동안 받은 하트 수
 */
public record RoutineStatsResponse(
        int activeCount,
        int endedCount,
        int completedCount,
        Integer completionRate,
        Integer achievementRate,
        boolean verified,
        int weeklyHeartCount
) {

    public static RoutineStatsResponse from(RoutineStats stats) {
        EndedTrials ended = stats.ended();
        return new RoutineStatsResponse(stats.activeCount(), ended.endedCount(), ended.completedCount(),
                ended.completionRate(), ended.achievementRate(), stats.verified(), stats.weeklyHearts());
    }
}
