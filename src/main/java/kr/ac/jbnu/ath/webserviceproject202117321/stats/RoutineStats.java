package kr.ac.jbnu.ath.webserviceproject202117321.stats;

/**
 * 루틴 하나의 통계 (목록·상세에 함께 나감). 저장하지 않고 도전·후기 기록에서 그때그때 센다 (design.md 7-2).
 *
 * @param ended        끝난 도전 기록 (완주율·달성률·검증 배지)
 * @param activeCount  진행 중인 도전 수 (시작 전 예정·체험 포함, 내 루틴 하기 제외)
 * @param weeklyHearts 최근 7일 동안 받은 하트 수 (이번 주 인기)
 */
public record RoutineStats(EndedTrials ended, int activeCount, int weeklyHearts) {

    public static final RoutineStats NONE = new RoutineStats(EndedTrials.NONE, 0, 0);

    /** 검증된 루틴: 끝난 도전 10건 이상 + 완주율·달성률 모두 70% 이상 */
    public boolean verified() {
        return ended.verified(StatsRules.VERIFIED_ROUTINE_MIN);
    }
}
